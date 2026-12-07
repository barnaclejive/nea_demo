package com.neademo.api.dataload;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;

import com.neademo.api.model.Anomaly;
import com.neademo.api.model.AnomalyRepository;
import com.neademo.api.model.TurbineRepository;

import org.springframework.stereotype.Component;

/**
 * Finds anomalous readings with simple rules and groups consecutive ones on the
 * same turbine into events.
 *
 * The rules are fixed thresholds chosen from the normal ranges in the data (see
 * docs/data_quality_examples.md). They are deliberately simple and explainable;
 * detecting subtler faults would need per-turbine baselines or a learned model.
 */
@Component
public class AnomalyDetector {

    /** Normal gearbox temperature stays under about 98 C; injected faults are 115 C and above. */
    public static final double GEARBOX_OVERHEAT_C = 105.0;

    /** Normal blade pitch stays under about 10 degrees. */
    public static final double PITCH_SPIKE_DEG = 20.0;

    /** Zero output is normal in light wind; at or above this speed a healthy turbine produces power. */
    public static final double ZERO_OUTPUT_MIN_WIND_MS = PowerCurve.RAMP_END_WIND_MS;

    /** Anomalous readings this close together are one event, so one missing reading does not split it. */
    static final Duration SAME_EVENT_GAP = Duration.ofMinutes(10);

    /** How far either side of new data to look, so events that straddle its edges are seen whole. */
    static final Duration MARGIN = Duration.ofHours(1);

    private static final DateTimeFormatter SQL_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private static final String ANOMALOUS_READINGS = """
            SELECT r.turbine_id, t.farm_id, UNIX_TIMESTAMP(r.ts), r.power_kw, r.wind_ms, r.pitch_deg, r.gearbox_temp_c
            FROM reading r
            STRAIGHT_JOIN turbine t ON t.id = r.turbine_id
            WHERE r.turbine_id IN (%%s) AND r.ts >= ?1 AND r.ts < ?2
              AND (r.gearbox_temp_c >= %s OR r.pitch_deg >= %s OR (r.power_kw = 0 AND r.wind_ms >= %s))
            ORDER BY r.turbine_id, r.ts
            """.formatted(GEARBOX_OVERHEAT_C, PITCH_SPIKE_DEG, ZERO_OUTPUT_MIN_WIND_MS);

    /** An anomalous reading, reduced to what the rules need. */
    record Flagged(int turbineId, int farmId, Instant ts, double powerKw, double windMs, double pitchDeg,
                   double gearboxTempC) {
    }

    private final EntityManager entityManager;
    private final AnomalyRepository anomalies;
    private final TurbineRepository turbines;

    public AnomalyDetector(EntityManager entityManager, AnomalyRepository anomalies, TurbineRepository turbines) {
        this.entityManager = entityManager;
        this.anomalies = anomalies;
        this.turbines = turbines;
    }

    /**
     * Re-detects anomalies around newly loaded readings and replaces the events
     * stored for that window. Returns the number of events now in the window.
     */
    public int detect(Instant firstReading, Instant lastReading) {
        Instant from = firstReading.minus(MARGIN);
        Instant to = lastReading.plus(MARGIN);

        // Read one margin further back than the window: an event that began before
        // the window then shows its true start, and is left alone rather than
        // re-created from the point where the window cuts it.
        // Turbines are named explicitly so MySQL reads by primary key range (see RollupCalculator).
        // Chunks are in id order, so the combined rows stay ordered by turbine, then time.
        List<Object[]> rows = new ArrayList<>();
        for (String turbineIds : IdChunks.of(turbines.findAllIds())) {
            @SuppressWarnings("unchecked")
            List<Object[]> chunk = entityManager.createNativeQuery(ANOMALOUS_READINGS.formatted(turbineIds))
                    .setParameter(1, SQL_TIME.format(from.minus(MARGIN)))
                    .setParameter(2, SQL_TIME.format(to))
                    .getResultList();
            rows.addAll(chunk);
        }

        List<Flagged> flagged = rows.stream().map(row -> new Flagged(
                ((Number) row[0]).intValue(), ((Number) row[1]).intValue(),
                Instant.ofEpochSecond(((Number) row[2]).longValue()),
                ((Number) row[3]).doubleValue(), ((Number) row[4]).doubleValue(),
                ((Number) row[5]).doubleValue(), ((Number) row[6]).doubleValue())).toList();

        List<Anomaly> events = groupIntoEvents(flagged).stream()
                .filter(event -> !event.getStartedAt().isBefore(from) && event.getStartedAt().isBefore(to))
                .toList();

        anomalies.deleteStartedBetween(from, to);
        anomalies.saveAll(events);
        return events.size();
    }

    /**
     * Pure grouping logic: readings must be ordered by turbine, then time. A
     * reading can break more than one rule, in which case it counts toward an
     * event of each type.
     */
    static List<Anomaly> groupIntoEvents(List<Flagged> readings) {
        List<Anomaly> events = new ArrayList<>();
        Map<Anomaly.Type, Run> open = new EnumMap<>(Anomaly.Type.class);
        int currentTurbine = -1;

        for (Flagged reading : readings) {
            if (reading.turbineId() != currentTurbine) {
                open.values().forEach(run -> events.add(run.toAnomaly()));
                open.clear();
                currentTurbine = reading.turbineId();
            }
            for (Anomaly.Type type : Anomaly.Type.values()) {
                if (!breaksRule(type, reading)) {
                    continue;
                }
                Run run = open.get(type);
                if (run != null && Duration.between(run.last, reading.ts()).compareTo(SAME_EVENT_GAP) > 0) {
                    events.add(run.toAnomaly());
                    run = null;
                }
                if (run == null) {
                    run = new Run(type, reading);
                    open.put(type, run);
                }
                run.add(reading);
            }
        }
        open.values().forEach(run -> events.add(run.toAnomaly()));
        return events;
    }

    private static boolean breaksRule(Anomaly.Type type, Flagged reading) {
        return switch (type) {
            case GEARBOX_OVERHEAT -> reading.gearboxTempC() >= GEARBOX_OVERHEAT_C;
            case PITCH_SPIKE -> reading.pitchDeg() >= PITCH_SPIKE_DEG;
            case ZERO_OUTPUT_IN_WIND -> reading.powerKw() == 0.0 && reading.windMs() >= ZERO_OUTPUT_MIN_WIND_MS;
        };
    }

    /** Consecutive anomalous readings of one type on one turbine. */
    private static final class Run {
        private final Anomaly.Type type;
        private final int turbineId;
        private final int farmId;
        private final Instant first;
        private Instant last;
        private int count;
        private double peak = Double.NEGATIVE_INFINITY;
        private double maxWind = Double.NEGATIVE_INFINITY;

        Run(Anomaly.Type type, Flagged reading) {
            this.type = type;
            this.turbineId = reading.turbineId();
            this.farmId = reading.farmId();
            this.first = reading.ts();
        }

        void add(Flagged reading) {
            last = reading.ts();
            count++;
            peak = Math.max(peak, switch (type) {
                case GEARBOX_OVERHEAT -> reading.gearboxTempC();
                case PITCH_SPIKE -> reading.pitchDeg();
                case ZERO_OUTPUT_IN_WIND -> reading.powerKw();
            });
            maxWind = Math.max(maxWind, reading.windMs());
        }

        Anomaly toAnomaly() {
            // For zero output the telling number is the wind it happened in.
            BigDecimal context = type == Anomaly.Type.ZERO_OUTPUT_IN_WIND ? BigDecimal.valueOf(maxWind) : null;
            return new Anomaly(turbineId, farmId, type, first, last, count, BigDecimal.valueOf(peak), context);
        }
    }
}
