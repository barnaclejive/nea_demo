package com.neademo.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import com.neademo.api.dataload.ReferenceDataLoader;
import com.neademo.api.dataload.TelemetryLoader;
import com.neademo.api.model.ImportFile;
import com.neademo.api.model.Reading;
import com.neademo.api.model.ReadingId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Loads small telemetry files into a real MySQL and checks the readings, the
 * rollups and the detected anomalies. Each test uses its own day so tests do
 * not see each other's data.
 */
class TelemetryLoadTest extends MySqlTest {

    private static final String HEADER =
            "turbine_id,farm_id,timestamp,received_at,power_output_kw,wind_speed_ms,rotor_rpm,blade_pitch_deg,gearbox_temp_c\n";

    @Autowired
    ReferenceDataLoader referenceData;

    @Autowired
    TelemetryLoader loader;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    EntityManager entityManager;

    @TempDir
    Path dir;

    @BeforeEach
    void loadFleet() throws Exception {
        Files.writeString(dir.resolve("farms.csv"), """
                farm_id,farm_name,latitude,longitude
                FARM01,Prairie Ridge,41.25,-96.53
                FARM02,High Plains,39.75,-101.22
                """);
        Files.writeString(dir.resolve("turbines.csv"), """
                turbine_id,farm_id,farm_name,latitude,longitude,rated_power_kw
                TURB001,FARM01,Prairie Ridge,41.263,-96.518,3500
                TURB002,FARM02,High Plains,39.741,-101.207,3360
                TURB003,FARM01,Prairie Ridge,41.221,-96.556,3500
                """);
        referenceData.load(dir);
    }

    /** One CSV line; times are HH:mm on the given day. */
    private static String row(String turbine, String day, String measured, String received,
                              String power, String wind, String pitch, String temp) {
        String farm = turbine.equals("TURB002") ? "FARM02" : "FARM01";
        return "%s,%s,%sT%s:00Z,%sT%s:00Z,%s,%s,13.0,%s,%s\n".formatted(
                turbine, farm, day, measured, day, received, power, wind, pitch, temp);
    }

    private Path write(String content) throws Exception {
        Path file = dir.resolve("telemetry-" + UUID.randomUUID() + ".csv");
        Files.writeString(file, HEADER + content);
        return file;
    }

    private int turbineId(String code) {
        return jdbc.sql("SELECT id FROM turbine WHERE code = ?").param(code).query(Integer.class).single();
    }

    private Map<String, Object> hourly(String turbine, String bucket) {
        return jdbc.sql("SELECT * FROM turbine_hourly WHERE turbine_id = ? AND bucket_start = ?")
                .param(turbineId(turbine)).param(bucket).query().singleRow();
    }

    @Test
    void loadsReadingsCountsLateOnesAndRejectsBadRows() throws Exception {
        String day = "2030-01-01";
        Path file = write(
                row("TURB001", day, "10:00", "10:02", "2000.0", "8.0", "3.0", "80.0")
                + row("TURB001", day, "10:05", "10:23", "2000.0", "8.0", "3.0", "80.0")   // 18 minutes late
                + row("TURB999", day, "10:00", "10:02", "2000.0", "8.0", "3.0", "80.0")   // unknown turbine
                + row("TURB001", day, "10:10", "10:12", "not-a-number", "8.0", "3.0", "80.0"));

        ImportFile result = loader.loadFile(file);

        assertThat(result.getStatus()).isEqualTo(ImportFile.Status.LOADED);
        assertThat(result.getRowsRead()).isEqualTo(4);
        assertThat(result.getRowsLoaded()).isEqualTo(2);
        assertThat(result.getRowsLate()).isEqualTo(1);
        assertThat(result.getRowsRejected()).isEqualTo(2);

        // Times survive the round trip as UTC, whatever zone the machine is in.
        Reading reading = entityManager.find(Reading.class,
                new ReadingId(turbineId("TURB001"), Instant.parse("2030-01-01T10:05:00Z")));
        assertThat(reading.getReceivedAt()).isEqualTo(Instant.parse("2030-01-01T10:23:00Z"));
        assertThat(reading.getPowerKw()).isEqualByComparingTo("2000.0");
    }

    @Test
    void loadingTheSameFileAgainAddsNothing() throws Exception {
        String day = "2030-01-02";
        Path file = write(
                row("TURB001", day, "10:00", "10:02", "2000.0", "8.0", "3.0", "80.0")
                + row("TURB001", day, "10:05", "10:07", "2100.0", "8.5", "3.0", "80.0"));

        loader.loadFile(file);
        ImportFile second = loader.loadFile(file);

        assertThat(second.getRowsLoaded()).isZero();
        assertThat(second.getRowsDuplicate()).isEqualTo(2);
        assertThat(hourly("TURB001", "2030-01-02 10:00:00").get("reading_count")).isEqualTo(2);
    }

    @Test
    void buildsTurbineAndFarmRollups() throws Exception {
        String day = "2030-01-03";
        loader.loadFile(write(
                row("TURB001", day, "10:00", "10:02", "2000.0", "8.0", "3.0", "80.0")
                + row("TURB001", day, "10:05", "10:23", "2200.0", "8.0", "4.0", "84.0")
                + row("TURB001", day, "11:00", "11:01", "1000.0", "5.0", "5.0", "78.0")
                + row("TURB002", day, "10:00", "10:01", "1500.0", "2.0", "6.0", "75.0")));

        Map<String, Object> hour = hourly("TURB001", "2030-01-03 10:00:00");
        assertThat(hour.get("reading_count")).isEqualTo(2);
        assertThat(hour.get("late_count")).isEqualTo(1);
        assertThat((BigDecimal) hour.get("power_sum_kw")).isEqualByComparingTo("4200.0");
        assertThat((BigDecimal) hour.get("rated_power_sum_kw")).isEqualByComparingTo("7000.0");
        // Power curve at 8 m/s: 3500 x (0.152 + 0.060 x 8) = 2212 kW per reading.
        assertThat((BigDecimal) hour.get("expected_power_sum_kw")).isEqualByComparingTo("4424.0");
        assertThat((BigDecimal) hour.get("pitch_max_deg")).isEqualByComparingTo("4.0");
        assertThat((BigDecimal) hour.get("gearbox_temp_max_c")).isEqualByComparingTo("84.0");

        // Daily combines the hours. At 5 m/s the ramp gives 3500 x 0.452 x 2/3 = 1054.7 kW.
        Map<String, Object> daily = jdbc.sql("SELECT * FROM turbine_daily WHERE turbine_id = ? AND bucket_start = ?")
                .param(turbineId("TURB001")).param("2030-01-03 00:00:00").query().singleRow();
        assertThat(daily.get("reading_count")).isEqualTo(3);
        assertThat((BigDecimal) daily.get("expected_power_sum_kw")).isEqualByComparingTo("5478.7");

        // FARM01 has two turbines; only one reported in this hour.
        Map<String, Object> farm = jdbc.sql("""
                SELECT fh.* FROM farm_hourly fh JOIN farm f ON f.id = fh.farm_id
                WHERE f.code = 'FARM01' AND fh.bucket_start = '2030-01-03 10:00:00'
                """).query().singleRow();
        assertThat(farm.get("turbine_count")).isEqualTo(2);
        assertThat(farm.get("reporting_count")).isEqualTo(1);
        assertThat(farm.get("expected_count")).isEqualTo(24);
        assertThat(farm.get("reading_count")).isEqualTo(2);

        // Below the cut-in wind speed nothing is expected.
        assertThat((BigDecimal) hourly("TURB002", "2030-01-03 10:00:00").get("expected_power_sum_kw"))
                .isEqualByComparingTo("0.0");
    }

    @Test
    void aLateReadingInALaterFileUpdatesTheRollupItBelongsTo() throws Exception {
        String day = "2030-01-04";
        loader.loadFile(write(row("TURB001", day, "10:00", "10:02", "2000.0", "8.0", "3.0", "80.0")));
        assertThat(hourly("TURB001", "2030-01-04 10:00:00").get("reading_count")).isEqualTo(1);

        loader.loadFile(write(row("TURB001", day, "10:20", "10:45", "2100.0", "8.0", "3.0", "80.0")));

        Map<String, Object> hour = hourly("TURB001", "2030-01-04 10:00:00");
        assertThat(hour.get("reading_count")).isEqualTo(2);
        assertThat(hour.get("late_count")).isEqualTo(1);
        assertThat((BigDecimal) hour.get("power_sum_kw")).isEqualByComparingTo("4100.0");
    }

    @Test
    void detectsEachAnomalyTypeAsOneEventAndIsRepeatable() throws Exception {
        String day = "2030-01-05";
        Path file = write(
                row("TURB001", day, "09:00", "09:02", "2000.0", "8.0", "3.0", "80.0")
                + row("TURB001", day, "11:00", "11:02", "2200.0", "10.7", "3.8", "126.5")
                + row("TURB001", day, "11:05", "11:07", "2200.0", "10.7", "3.8", "126.5")
                + row("TURB001", day, "11:10", "11:12", "2200.0", "10.7", "3.8", "126.5")
                + row("TURB001", day, "12:00", "12:01", "2100.0", "9.9", "44.0", "70.2")
                + row("TURB002", day, "10:00", "10:01", "0.0", "12.0", "12.5", "68.0")
                + row("TURB002", day, "10:05", "10:06", "0.0", "12.0", "12.5", "68.0")
                + row("TURB002", day, "10:15", "10:16", "0.0", "12.0", "12.5", "68.0")    // 10:10 missing
                + row("TURB002", day, "13:00", "13:01", "0.0", "2.0", "6.0", "74.0"));    // calm: normal

        loader.loadFile(file);
        loader.loadFile(file);

        List<Map<String, Object>> events = jdbc.sql("""
                SELECT t.code, a.type, a.severity, TIME(a.started_at) AS started, TIME(a.ended_at) AS ended,
                       a.reading_count, a.peak_value, a.context_value
                FROM anomaly a JOIN turbine t ON t.id = a.turbine_id
                WHERE a.started_at >= '2030-01-05' AND a.started_at < '2030-01-06'
                ORDER BY a.started_at
                """).query().listOfRows();

        assertThat(events).hasSize(3);
        assertThat(events.get(0)).containsEntry("code", "TURB002").containsEntry("type", "ZERO_OUTPUT_IN_WIND")
                .containsEntry("severity", "CRITICAL").containsEntry("reading_count", 3);
        assertThat(events.get(0).get("started").toString()).startsWith("10:00");
        assertThat(events.get(0).get("ended").toString()).startsWith("10:15");
        assertThat((BigDecimal) events.get(0).get("context_value")).isEqualByComparingTo("12.0");
        assertThat(events.get(1)).containsEntry("code", "TURB001").containsEntry("type", "GEARBOX_OVERHEAT")
                .containsEntry("reading_count", 3);
        assertThat((BigDecimal) events.get(1).get("peak_value")).isEqualByComparingTo("126.5");
        assertThat(events.get(2)).containsEntry("type", "PITCH_SPIKE").containsEntry("severity", "WARNING")
                .containsEntry("reading_count", 1);
    }

    @Test
    void remembersTheNewestReadingPerTurbine() throws Exception {
        String day = "2031-06-01";   // later than every other test's data
        loader.loadFile(write(
                row("TURB003", day, "10:00", "10:02", "2000.0", "8.0", "3.0", "80.0")
                + row("TURB003", day, "10:05", "10:07", "2345.6", "9.0", "3.0", "81.0")));

        Map<String, Object> latest = jdbc.sql("SELECT * FROM turbine_latest WHERE turbine_id = ?")
                .param(turbineId("TURB003")).query().singleRow();
        assertThat(latest.get("ts").toString()).startsWith("2031-06-01T10:05");
        assertThat((BigDecimal) latest.get("power_kw")).isEqualByComparingTo("2345.6");
    }
}
