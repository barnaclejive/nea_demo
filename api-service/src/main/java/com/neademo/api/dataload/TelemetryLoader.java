package com.neademo.api.dataload;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import com.neademo.api.model.ImportFile;
import com.neademo.api.model.ImportFileRepository;
import com.neademo.api.model.TurbineRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Loads telemetry CSV files into the reading table, then brings the rollups and
 * anomalies up to date for the time span each file covers.
 *
 * A file is read as a stream and inserted in chunks, so memory use does not grow
 * with file size. A reading that already exists (same turbine and timestamp) is
 * kept and the incoming copy ignored, so loading a file twice is harmless. Each
 * file is one transaction: it is either fully loaded with its rollups, or not at all.
 */
@Component
public class TelemetryLoader {

    private static final Logger log = LoggerFactory.getLogger(TelemetryLoader.class);

    private static final List<String> COLUMNS = List.of("turbine_id", "timestamp", "received_at",
            "power_output_kw", "wind_speed_ms", "rotor_rpm", "blade_pitch_deg", "gearbox_temp_c");
    private static final int CHUNK_ROWS = 1000;
    private static final int VALUES_PER_ROW = 8;
    private static final Duration LATE_AFTER = Duration.ofMinutes(RollupCalculator.LATE_AFTER_MINUTES);

    private final EntityManager entityManager;
    private final TurbineRepository turbines;
    private final ImportFileRepository importFiles;
    private final RollupCalculator rollups;
    private final AnomalyDetector anomalies;
    private final TransactionTemplate transaction;

    public TelemetryLoader(EntityManager entityManager, TurbineRepository turbines, ImportFileRepository importFiles,
                           RollupCalculator rollups, AnomalyDetector anomalies,
                           PlatformTransactionManager transactionManager) {
        this.entityManager = entityManager;
        this.turbines = turbines;
        this.importFiles = importFiles;
        this.rollups = rollups;
        this.anomalies = anomalies;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Loads every CSV in the folder in name order, skipping files already loaded. */
    public void loadDirectory(Path telemetryDir) {
        List<Path> files;
        try (Stream<Path> listing = Files.list(telemetryDir)) {
            files = listing.filter(path -> path.getFileName().toString().endsWith(".csv")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not list " + telemetryDir, e);
        }
        long started = System.nanoTime();
        long rows = 0;
        int loaded = 0;
        int skipped = 0;
        int failed = 0;
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            String name = file.getFileName().toString();
            if (importFiles.findByFileName(name).map(f -> f.getStatus() == ImportFile.Status.LOADED).orElse(false)) {
                skipped++;
                continue;
            }
            long fileStarted = System.nanoTime();
            ImportFile result = loadFile(file);
            if (result.getStatus() == ImportFile.Status.LOADED) {
                loaded++;
                rows += result.getRowsLoaded();
                log.info("[{}/{}] {}: {} rows loaded, {} duplicates, {} rejected, {} ms", i + 1, files.size(), name,
                        result.getRowsLoaded(), result.getRowsDuplicate(), result.getRowsRejected(),
                        (System.nanoTime() - fileStarted) / 1_000_000);
            } else {
                failed++;
                log.error("[{}/{}] {} failed: {}", i + 1, files.size(), name, result.getError());
            }
        }
        long seconds = Math.max(1, (System.nanoTime() - started) / 1_000_000_000);
        log.info("Telemetry load finished: {} files loaded ({} rows, {} rows/s), {} already loaded, {} failed, {} s",
                loaded, rows, rows / seconds, skipped, failed, seconds);
    }

    /** Loads one file, whether or not it was loaded before, and records the outcome. */
    public ImportFile loadFile(Path file) {
        String name = file.getFileName().toString();
        ImportFile record = transaction.execute(status -> {
            ImportFile entry = importFiles.findByFileName(name).orElseGet(() -> new ImportFile(name));
            entry.started(Instant.now());
            return importFiles.save(entry);
        });
        try {
            return transaction.execute(status -> {
                Counts counts = insertReadings(file);
                if (counts.first != null) {
                    entityManager.flush();
                    rollups.recalculate(counts.first, counts.last);
                    anomalies.detect(counts.first, counts.last);
                }
                record.loaded(Instant.now(), counts.read, counts.inserted, counts.sent - counts.inserted,
                        counts.late, counts.rejected);
                ImportFile saved = importFiles.save(record);
                entityManager.flush();
                entityManager.clear();
                return saved;
            });
        } catch (RuntimeException e) {
            log.warn("Loading {} failed", name, e);
            return transaction.execute(status -> {
                record.failed(Instant.now(), e.getMessage());
                return importFiles.save(record);
            });
        }
    }

    private static final class Counts {
        int read;
        int sent;
        int inserted;
        int late;
        int rejected;
        Instant first;
        Instant last;
    }

    private Counts insertReadings(Path file) {
        Map<String, Integer> turbineIds = new HashMap<>();
        turbines.findAll().forEach(turbine -> turbineIds.put(turbine.getCode(), turbine.getId()));

        Counts counts = new Counts();
        List<Object[]> chunk = new ArrayList<>(CHUNK_ROWS);
        CsvFile.forEachRow(file, COLUMNS, row -> {
            counts.read++;
            Object[] values = parse(row, turbineIds, counts);
            if (values == null) {
                counts.rejected++;
                if (counts.rejected <= 5) {
                    log.warn("{} line {} rejected: unknown turbine or unreadable value", file.getFileName(), row.lineNumber());
                }
                return;
            }
            chunk.add(values);
            if (chunk.size() == CHUNK_ROWS) {
                counts.inserted += insertChunk(chunk);
                counts.sent += chunk.size();
                chunk.clear();
            }
        });
        if (!chunk.isEmpty()) {
            counts.inserted += insertChunk(chunk);
            counts.sent += chunk.size();
        }
        return counts;
    }

    /** Returns the values to insert, or null if the row cannot be used. */
    private static Object[] parse(CsvFile.Row row, Map<String, Integer> turbineIds, Counts counts) {
        try {
            Integer turbineId = turbineIds.get(row.get("turbine_id"));
            if (turbineId == null) {
                return null;
            }
            Instant measured = Instant.parse(row.get("timestamp"));
            Instant received = Instant.parse(row.get("received_at"));
            Object[] values = {
                    turbineId, sqlTime(row.get("timestamp")), sqlTime(row.get("received_at")),
                    new BigDecimal(row.get("power_output_kw")), new BigDecimal(row.get("wind_speed_ms")),
                    new BigDecimal(row.get("rotor_rpm")), new BigDecimal(row.get("blade_pitch_deg")),
                    new BigDecimal(row.get("gearbox_temp_c"))};
            if (Duration.between(measured, received).compareTo(LATE_AFTER) >= 0) {
                counts.late++;
            }
            if (counts.first == null || measured.isBefore(counts.first)) {
                counts.first = measured;
            }
            if (counts.last == null || measured.isAfter(counts.last)) {
                counts.last = measured;
            }
            return values;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** "2026-01-01T00:05:00Z" to "2026-01-01 00:05:00". Already validated by Instant.parse; the session is UTC. */
    private static String sqlTime(String isoUtc) {
        return isoUtc.substring(0, 10) + ' ' + isoUtc.substring(11, 19);
    }

    /** One multi-row INSERT IGNORE. Returns the number of rows actually inserted (the rest already existed). */
    private int insertChunk(List<Object[]> rows) {
        Query query = entityManager.createNativeQuery(insertSql(rows.size()));
        int position = 1;
        for (Object[] row : rows) {
            for (Object value : row) {
                query.setParameter(position++, value);
            }
        }
        return query.executeUpdate();
    }

    private final Map<Integer, String> insertSqlBySize = new HashMap<>();

    private String insertSql(int rowCount) {
        return insertSqlBySize.computeIfAbsent(rowCount, size -> {
            StringBuilder sql = new StringBuilder("INSERT IGNORE INTO reading (turbine_id, ts, received_at, power_kw, "
                    + "wind_ms, rotor_rpm, pitch_deg, gearbox_temp_c) VALUES ");
            int position = 1;
            for (int row = 0; row < size; row++) {
                sql.append(row == 0 ? "(" : ",(");
                for (int value = 0; value < VALUES_PER_ROW; value++) {
                    sql.append(value == 0 ? "?" : ",?").append(position++);
                }
                sql.append(')');
            }
            return sql.toString();
        });
    }
}
