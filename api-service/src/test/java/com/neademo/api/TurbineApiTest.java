package com.neademo.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;

/** Turbine drill-down endpoints against the hand-checkable fleet described in {@link FleetApiTest}. */
class TurbineApiTest extends FleetApiTest {

    private static final String MORNING = "?from=" + at("10:00") + "&to=" + at("12:30");

    @Test
    void turbineDetailShowsFarmLatestReadingAndStatus() throws Exception {
        api("/turbines/TURB901")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TURB901"))
                .andExpect(jsonPath("$.farmCode").value("FARM91"))
                .andExpect(jsonPath("$.farmName").value("North Ridge"))
                .andExpect(jsonPath("$.latitude").value(41.263))
                .andExpect(jsonPath("$.ratedPowerKw").value(3000.0))
                .andExpect(jsonPath("$.status").value("CRITICAL"))
                .andExpect(jsonPath("$.latest.ts").value(at("12:00")))
                .andExpect(jsonPath("$.latest.receivedAt").value(at("12:02")))
                .andExpect(jsonPath("$.latest.gearboxTempC").value(80.0));
        api("/turbines/TURB902").andExpect(jsonPath("$.status").value("WARNING"));
        api("/turbines/TURB903").andExpect(jsonPath("$.status").value("OK"));
    }

    @Test
    void aShortRangeIsChartedFromRawReadingsWithGapsAndAnomalies() throws Exception {
        api("/turbines/TURB901/series" + MORNING)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolution").value("RAW"))
                .andExpect(jsonPath("$.bucketSeconds").value(300))
                .andExpect(jsonPath("$.points", hasSize(23)))
                .andExpect(jsonPath("$.points[0].t").value(at("10:00")))
                .andExpect(jsonPath("$.points[0].powerKw").value(1500.0))
                .andExpect(jsonPath("$.points[0].expectedPowerKw").value(1896.0))  // 3000 x (0.152 + 0.060 x 8)
                .andExpect(jsonPath("$.points[0].gearboxTempMaxC").value(80.0))
                .andExpect(jsonPath("$.points[0].readingCount").value(1))
                .andExpect(jsonPath("$.points[0].expectedCount").value(1))
                // The two missing readings are one gap; nothing after the end of the data counts as missing.
                .andExpect(jsonPath("$.gaps", hasSize(1)))
                .andExpect(jsonPath("$.gaps[0].from").value(at("10:20")))
                .andExpect(jsonPath("$.gaps[0].to").value(at("10:30")))
                .andExpect(jsonPath("$.anomalies", hasSize(1)))
                .andExpect(jsonPath("$.anomalies[0].turbineCode").value("TURB901"))
                .andExpect(jsonPath("$.anomalies[0].farmCode").value("FARM91"))
                .andExpect(jsonPath("$.anomalies[0].type").value("GEARBOX_OVERHEAT"))
                .andExpect(jsonPath("$.anomalies[0].severity").value("CRITICAL"))
                .andExpect(jsonPath("$.anomalies[0].startedAt").value(at("11:40")))
                .andExpect(jsonPath("$.anomalies[0].endedAt").value(at("11:50")))
                .andExpect(jsonPath("$.anomalies[0].durationMinutes").value(15))
                .andExpect(jsonPath("$.anomalies[0].readingCount").value(3))
                .andExpect(jsonPath("$.anomalies[0].peakValue").value(126.5))
                .andExpect(jsonPath("$.anomalies[0].peakUnit").value("°C"))
                .andExpect(jsonPath("$.anomalies[0].description").value("Gearbox at 126.5 °C (limit 105 °C)"));

        // A turbine that went silent has a gap from its last reading to the end of the data.
        api("/turbines/TURB902/series" + MORNING)
                .andExpect(jsonPath("$.points", hasSize(13)))
                .andExpect(jsonPath("$.gaps", hasSize(1)))
                .andExpect(jsonPath("$.gaps[0].from").value(at("11:05")))
                .andExpect(jsonPath("$.gaps[0].to").value(at("12:00")))
                .andExpect(jsonPath("$.anomalies", hasSize(3)))
                .andExpect(jsonPath("$.anomalies[*].startedAt", contains(at("10:50"), at("10:30"), at("10:10"))));

        // An event only has to overlap the range, not start in it.
        api("/turbines/TURB901/series?from=" + at("11:45") + "&to=" + at("12:00"))
                .andExpect(jsonPath("$.anomalies", hasSize(1)));
    }

    @Test
    void longerRangesAreChartedFromHourlyThenDailyRollups() throws Exception {
        // Three days is 864 five-minute slots (over the 600 default) but only 72 hours.
        api("/turbines/TURB901/series?from=2040-03-08T00:00:00Z&to=2040-03-11T00:00:00Z")
                .andExpect(jsonPath("$.resolution").value("HOURLY"))
                .andExpect(jsonPath("$.bucketSeconds").value(3600))
                .andExpect(jsonPath("$.points[*].t", contains(at("10:00"), at("11:00"), at("12:00"))))
                .andExpect(jsonPath("$.points[0].readingCount").value(10))
                .andExpect(jsonPath("$.points[0].expectedCount").value(12))
                // Hour 11: nine readings at 80.0 and three at 126.5. The average hides the spike; the max keeps it.
                .andExpect(jsonPath("$.points[1].gearboxTempC").value(91.6))
                .andExpect(jsonPath("$.points[1].gearboxTempMaxC").value(126.5))
                .andExpect(jsonPath("$.points[1].powerKw").value(1500.0))
                .andExpect(jsonPath("$.points[1].expectedPowerKw").value(1896.0))
                .andExpect(jsonPath("$.points[2].readingCount").value(1))
                .andExpect(jsonPath("$.points[2].expectedCount").value(1))         // the data ends at 12:00
                // Every empty hour before the data is one gap.
                .andExpect(jsonPath("$.gaps", hasSize(1)))
                .andExpect(jsonPath("$.gaps[0].from").value("2040-03-08T00:00:00Z"))
                .andExpect(jsonPath("$.gaps[0].to").value(at("10:00")))
                .andExpect(jsonPath("$.anomalies", hasSize(1)));

        // The same three days fit as raw readings if the caller allows more points.
        api("/turbines/TURB901/series?from=2040-03-08T00:00:00Z&to=2040-03-11T00:00:00Z&maxPoints=1000")
                .andExpect(jsonPath("$.resolution").value("RAW"));

        // Seventy days is 1,680 hours, so daily.
        api("/turbines/TURB901/series?from=2040-01-01T00:00:00Z&to=2040-03-11T00:00:00Z")
                .andExpect(jsonPath("$.resolution").value("DAILY"))
                .andExpect(jsonPath("$.bucketSeconds").value(86400))
                .andExpect(jsonPath("$.points", hasSize(1)))
                .andExpect(jsonPath("$.points[0].t").value("2040-03-10T00:00:00Z"))
                .andExpect(jsonPath("$.points[0].readingCount").value(23))
                .andExpect(jsonPath("$.points[0].gearboxTempMaxC").value(126.5));
    }

    @Test
    void readingsPageNewestFirstWithoutRepeatingOrSkippingAny() throws Exception {
        List<String> seen = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            String json = api("/turbines/TURB901/readings" + MORNING + "&limit=10"
                    + (cursor == null ? "" : "&before=" + cursor))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            seen.addAll(JsonPath.<List<String>>read(json, "$.items[*].ts"));
            cursor = JsonPath.read(json, "$.nextCursor");
            pages++;
        } while (cursor != null);

        assertThat(pages).isEqualTo(3);                                    // 10 + 10 + 3
        assertThat(seen).hasSize(23).doesNotHaveDuplicates().isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(seen.getFirst()).isEqualTo(at("12:00"));
        assertThat(seen.getLast()).isEqualTo(at("10:00"));
        assertThat(seen).doesNotContain(at("10:20"), at("10:25"));

        // A page that ends exactly on the last row has no next page.
        api("/turbines/TURB901/readings" + MORNING + "&limit=23")
                .andExpect(jsonPath("$.items", hasSize(23)))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void readingsCarryDelayExpectedPowerAndTheAnomaliesTheyFallIn() throws Exception {
        // 'from' is inclusive and 'to' exclusive: 10:00 and 10:05 only.
        api("/turbines/TURB901/readings?from=" + at("10:00") + "&to=" + at("10:10"))
                .andExpect(jsonPath("$.items[*].ts", contains(at("10:05"), at("10:00"))))
                .andExpect(jsonPath("$.items[0].receivedAt").value(at("10:23")))
                .andExpect(jsonPath("$.items[0].delayMinutes").value(18))
                .andExpect(jsonPath("$.items[0].late").value(true))
                .andExpect(jsonPath("$.items[0].powerKw").value(1500.0))
                .andExpect(jsonPath("$.items[0].expectedPowerKw").value(1896.0))
                .andExpect(jsonPath("$.items[0].windMs").value(8.0))
                .andExpect(jsonPath("$.items[0].anomalyTypes", empty()))
                .andExpect(jsonPath("$.items[1].delayMinutes").value(2))
                .andExpect(jsonPath("$.items[1].late").value(false));

        api("/turbines/TURB901/readings?from=" + at("11:35") + "&to=" + at("12:00"))
                .andExpect(jsonPath("$.items[*].ts",
                        contains(at("11:55"), at("11:50"), at("11:45"), at("11:40"), at("11:35"))))
                .andExpect(jsonPath("$.items[0].anomalyTypes", empty()))
                .andExpect(jsonPath("$.items[1].anomalyTypes", contains("GEARBOX_OVERHEAT")))
                .andExpect(jsonPath("$.items[3].anomalyTypes", contains("GEARBOX_OVERHEAT")))
                .andExpect(jsonPath("$.items[3].gearboxTempC").value(126.5))
                .andExpect(jsonPath("$.items[4].anomalyTypes", empty()));
    }

    @Test
    void readingsExportIsCsvOldestFirst() throws Exception {
        String csv = api("/turbines/TURB901/readings.csv" + MORNING)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();

        List<String> lines = csv.lines().toList();
        assertThat(lines).hasSize(24);                                     // header + 23 readings
        assertThat(lines.get(0)).isEqualTo("turbine,ts,received_at,delay_minutes,late,power_kw,expected_power_kw,"
                + "wind_ms,rotor_rpm,pitch_deg,gearbox_temp_c,anomaly_types");
        assertThat(lines.get(1)).isEqualTo("TURB901,2040-03-10T10:00:00Z,2040-03-10T10:02:00Z,2,false,"
                + "1500.0,1896.0,8.0,13.0,3.0,80.0,");
        assertThat(lines.get(2)).startsWith("TURB901,2040-03-10T10:05:00Z,2040-03-10T10:23:00Z,18,true,");
        assertThat(lines.get(23)).startsWith("TURB901,2040-03-10T12:00:00Z");
        assertThat(lines).filteredOn(line -> line.endsWith(",GEARBOX_OVERHEAT")).hasSize(3);
    }

    @Test
    void unknownTurbineIsNotFoundAndBadParametersAreRejected() throws Exception {
        for (String path : new String[] {"/turbines/NOPE", "/turbines/NOPE/series" + MORNING,
                "/turbines/NOPE/readings" + MORNING, "/turbines/NOPE/readings.csv" + MORNING}) {
            api(path).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                    .andExpect(jsonPath("$.message").value("No turbine with code NOPE"));
        }
        api("/turbines/TURB901/series?from=" + at("12:00") + "&to=" + at("10:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        api("/turbines/TURB901/series").andExpect(status().isBadRequest());
        api("/turbines/TURB901/readings" + MORNING + "&limit=501").andExpect(status().isBadRequest());
        api("/turbines/TURB901/readings" + MORNING + "&before=nonsense").andExpect(status().isBadRequest());
        api("/turbines/TURB901/readings.csv?from=" + at("12:00") + "&to=" + at("10:00"))
                .andExpect(status().isBadRequest());
    }
}
