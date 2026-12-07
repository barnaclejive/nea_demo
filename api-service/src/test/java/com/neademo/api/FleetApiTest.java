package com.neademo.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import java.nio.file.Path;

import com.neademo.api.dataload.ReferenceDataLoader;
import com.neademo.api.dataload.TelemetryLoader;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Base for the endpoint tests. Empties the test database, then loads a fleet
 * small enough to check every figure by hand, through the real loader (so the
 * rollups and anomalies are the ones the application would build).
 *
 * <pre>
 * All on 2040-03-10; the data ends at 12:00.
 *
 * FARM91  TURB901  3000 kW  10:00-12:00 at 1500 kW in 8 m/s wind; 10:20 and 10:25 missing (23 readings);
 *                           10:05 arrived 18 minutes late; gearbox at 126.5 C from 11:40 to 11:50
 *         TURB902  3000 kW  10:00-11:00 at 3000 kW in 13 m/s wind, then silent (13 readings);
 *                           blade pitch 44 degrees at 10:10, 10:30 and 10:50 (three separate events)
 * FARM92  TURB903  4000 kW  10:00-12:00 at 2000 kW in 8 m/s wind (25 readings);
 *                           and 08:00, 08:05 at 1000 kW in 5 m/s wind (the "previous period")
 * </pre>
 */
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class FleetApiTest extends MySqlTest {

    static final String DAY = "2040-03-10";

    private static final String HEADER =
            "turbine_id,farm_id,timestamp,received_at,power_output_kw,wind_speed_ms,rotor_rpm,blade_pitch_deg,gearbox_temp_c\n";

    @Autowired
    MockMvc mvc;

    @Autowired
    ReferenceDataLoader referenceData;

    @Autowired
    TelemetryLoader telemetry;

    @Autowired
    JdbcClient jdbc;

    @BeforeAll
    void loadFleet(@TempDir Path dir) throws Exception {
        emptyDatabase();
        Files.writeString(dir.resolve("farms.csv"), """
                farm_id,farm_name,latitude,longitude
                FARM91,North Ridge,41.25,-96.53
                FARM92,South Plains,39.75,-101.22
                """);
        Files.writeString(dir.resolve("turbines.csv"), """
                turbine_id,farm_id,farm_name,latitude,longitude,rated_power_kw
                TURB901,FARM91,North Ridge,41.263,-96.518,3000
                TURB902,FARM91,North Ridge,41.221,-96.556,3000
                TURB903,FARM92,South Plains,39.741,-101.207,4000
                """);
        referenceData.load(dir);

        StringBuilder rows = new StringBuilder(HEADER);
        for (int minute = 10 * 60; minute <= 12 * 60; minute += 5) {
            if (minute != 10 * 60 + 20 && minute != 10 * 60 + 25) {
                boolean overheating = minute >= 11 * 60 + 40 && minute <= 11 * 60 + 50;
                int delay = minute == 10 * 60 + 5 ? 18 : 2;
                rows.append(row("TURB901", "FARM91", minute, delay, "1500.0", "8.0", "3.0", overheating ? "126.5" : "80.0"));
            }
            if (minute <= 11 * 60) {
                boolean spike = minute == 10 * 60 + 10 || minute == 10 * 60 + 30 || minute == 10 * 60 + 50;
                rows.append(row("TURB902", "FARM91", minute, 2, "3000.0", "13.0", spike ? "44.0" : "3.0", "80.0"));
            }
            rows.append(row("TURB903", "FARM92", minute, 2, "2000.0", "8.0", "3.0", "80.0"));
        }
        rows.append(row("TURB903", "FARM92", 8 * 60, 2, "1000.0", "5.0", "3.0", "80.0"));
        rows.append(row("TURB903", "FARM92", 8 * 60 + 5, 2, "1000.0", "5.0", "3.0", "80.0"));

        Path file = dir.resolve("telemetry.csv");
        Files.writeString(file, rows);
        telemetry.loadFile(file);
    }

    /**
     * Other test classes share this (throwaway) database and count its rows. Starting
     * from nothing makes this fleet's counts and "now" known; emptying it again
     * afterwards leaves the others as they expect. They load what they need themselves.
     */
    @AfterAll
    void emptyDatabase() {
        for (String table : new String[] {"reading", "turbine_latest", "turbine_hourly", "turbine_daily",
                "farm_hourly", "farm_daily", "anomaly", "import_file", "turbine", "farm"}) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }

    private static String row(String turbine, String farm, int minuteOfDay, int delayMinutes,
                              String power, String wind, String pitch, String temp) {
        return "%s,%s,%s,%s,%s,%s,13.0,%s,%s\n".formatted(turbine, farm, time(minuteOfDay),
                time(minuteOfDay + delayMinutes), power, wind, pitch, temp);
    }

    private static String time(int minuteOfDay) {
        return "%sT%02d:%02d:00Z".formatted(DAY, minuteOfDay / 60, minuteOfDay % 60);
    }

    /** A time on the test day, from "HH:mm". */
    static String at(String hourMinute) {
        return DAY + "T" + hourMinute + ":00Z";
    }

    /** Calls the API as an authenticated client. The path is relative to /api/v1. */
    ResultActions api(String path, Object... uriVariables) throws Exception {
        return mvc.perform(get("/api/v1" + path, uriVariables).header("X-API-Key", "test-key"));
    }
}
