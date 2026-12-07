package com.neademo.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** Fleet and farm endpoints against the hand-checkable fleet described in {@link FleetApiTest}. */
class FleetAndFarmApiTest extends FleetApiTest {

    /** 10:00 to 12:05 is widened to the hours 10, 11 and 12; the previous period is 07:00 to 10:00. */
    private static final String MORNING = "?from=" + at("10:00") + "&to=" + at("12:05");

    @Test
    void fleetStatusReportsHowFarTheDataRunsAndWhoIsReporting() throws Exception {
        api("/fleet/status")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataThrough").value(at("12:00")))
                .andExpect(jsonPath("$.dataFrom").value(at("08:00")))
                .andExpect(jsonPath("$.farmCount").value(2))
                .andExpect(jsonPath("$.turbineCount").value(3))
                .andExpect(jsonPath("$.reportingTurbines").value(2))      // TURB902 went silent at 11:00
                .andExpect(jsonPath("$.thresholds.gearboxTempC").value(105.0))
                .andExpect(jsonPath("$.thresholds.pitchDeg").value(20.0))
                .andExpect(jsonPath("$.thresholds.zeroOutputMinWindMs").value(6.0));
    }

    @Test
    void fleetSummaryMatchesFiguresWorkedOutByHand() throws Exception {
        // Readings: 23 + 13 + 25 = 61. Power: 23 x 1500 + 13 x 3000 + 25 x 2000 = 123,500 kW.
        // Rated:    23 x 3000 + 13 x 3000 + 25 x 4000 = 208,000 kW.
        // Expected: 23 x 1896 + 13 x 2796 + 25 x 2528 = 143,156 kW (power curve at 8 and 13 m/s).
        // Due:      the data ends at 12:00, so each turbine owes 12 + 12 + 1 = 25 readings; 75 in all.
        api("/fleet/summary" + MORNING)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolution").value("HOURLY"))
                .andExpect(jsonPath("$.from").value(at("10:00")))
                .andExpect(jsonPath("$.to").value(at("13:00")))
                .andExpect(jsonPath("$.current.energyMwh").value(10.292))          // 123,500 x 5 / 60 / 1000
                .andExpect(jsonPath("$.current.expectedEnergyMwh").value(11.93))   // 143,156 x 5 / 60 / 1000
                .andExpect(jsonPath("$.current.capacityFactor").value(0.5938))     // 123,500 / 208,000
                .andExpect(jsonPath("$.current.completeness").value(0.8133))       // 61 / 75
                .andExpect(jsonPath("$.current.lateShare").value(0.0164))          // 1 / 61
                .andExpect(jsonPath("$.current.avgWindMs").value(9.1))             // (48 x 8 + 13 x 13) / 61
                .andExpect(jsonPath("$.current.anomalyCount").value(4))
                .andExpect(jsonPath("$.current.criticalCount").value(1))
                // Previous: TURB903's two readings of 1000 kW at 08:00 and 08:05.
                .andExpect(jsonPath("$.previous.energyMwh").value(0.167))
                .andExpect(jsonPath("$.previous.capacityFactor").value(0.25))
                .andExpect(jsonPath("$.previous.completeness").value(0.1667))      // 2 of the 12 due from 08:00
                .andExpect(jsonPath("$.previous.anomalyCount").value(0));
    }

    @Test
    void aRangeOverFourteenDaysIsAnsweredFromTheDailyRollups() throws Exception {
        api("/fleet/summary?from=2040-02-20T00:00:00Z&to=2040-03-11T00:00:00Z")
                .andExpect(jsonPath("$.resolution").value("DAILY"))
                .andExpect(jsonPath("$.current.energyMwh").value(10.458))          // all 63 readings: 125,500 kW
                // Nothing was loaded for the 20 days before: null, not zero.
                .andExpect(jsonPath("$.previous.energyMwh").value(nullValue()))
                .andExpect(jsonPath("$.previous.capacityFactor").value(nullValue()))
                .andExpect(jsonPath("$.previous.anomalyCount").value(0));

        api("/fleet/series?from=2040-02-20T00:00:00Z&to=2040-03-11T00:00:00Z")
                .andExpect(jsonPath("$.resolution").value("DAILY"))
                .andExpect(jsonPath("$.bucketSeconds").value(86400))
                .andExpect(jsonPath("$.points", hasSize(1)))
                .andExpect(jsonPath("$.points[0].t").value("2040-03-10T00:00:00Z"));
    }

    @Test
    void farmsAreComparedOnNormalisedFiguresWithStatusFromTheLastHour() throws Exception {
        api("/farms" + MORNING)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("FARM91", "FARM92")))
                .andExpect(jsonPath("$[0].name").value("North Ridge"))
                .andExpect(jsonPath("$[0].turbineCount").value(2))
                .andExpect(jsonPath("$[0].reportingTurbines").value(1))
                .andExpect(jsonPath("$[0].ratedPowerKw").value(6000.0))
                .andExpect(jsonPath("$[0].status").value("CRITICAL"))              // TURB901 overheated at 11:40
                .andExpect(jsonPath("$[0].current.capacityFactor").value(0.6806))  // 73,500 / 108,000
                .andExpect(jsonPath("$[0].current.completeness").value(0.72))      // 36 / 50
                .andExpect(jsonPath("$[0].current.anomalyCount").value(4))
                .andExpect(jsonPath("$[0].current.criticalCount").value(1))
                .andExpect(jsonPath("$[0].previousCapacityFactor").value(nullValue()))
                .andExpect(jsonPath("$[1].status").value("OK"))
                .andExpect(jsonPath("$[1].current.capacityFactor").value(0.5))
                .andExpect(jsonPath("$[1].current.completeness").value(1.0))
                .andExpect(jsonPath("$[1].current.anomalyCount").value(0))
                .andExpect(jsonPath("$[1].previousCapacityFactor").value(0.25));

        api("/farms/FARM92" + MORNING)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("FARM92"))
                .andExpect(jsonPath("$.name").value("South Plains"))
                .andExpect(jsonPath("$.current.capacityFactor").value(0.5));
    }

    @Test
    void farmSeriesAveragesCombinedOutputOverTheSlotsThatAreDue() throws Exception {
        api("/farms/FARM91/series" + MORNING)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolution").value("HOURLY"))
                .andExpect(jsonPath("$.bucketSeconds").value(3600))
                .andExpect(jsonPath("$.points[*].t", contains(at("10:00"), at("11:00"), at("12:00"))))
                // Hour 10: TURB901 10 x 1500 + TURB902 12 x 3000 = 51,000 kW over 12 slots.
                .andExpect(jsonPath("$.points[0].avgPowerKw").value(4250.0))
                .andExpect(jsonPath("$.points[0].completeness").value(0.9167))     // 22 / 24
                .andExpect(jsonPath("$.points[0].capacityFactor").value(0.7727))   // 51,000 / 66,000
                // Hour 12 has only its first slot so far: one reading of 1500 kW, one of two turbines.
                .andExpect(jsonPath("$.points[2].avgPowerKw").value(1500.0))
                .andExpect(jsonPath("$.points[2].completeness").value(0.5));
    }

    @Test
    void seriesBucketsAreMergedWhenThereAreMoreThanMaxPoints() throws Exception {
        api("/fleet/series" + MORNING + "&maxPoints=2")
                .andExpect(jsonPath("$.resolution").value("HOURLY"))
                .andExpect(jsonPath("$.bucketSeconds").value(7200))
                .andExpect(jsonPath("$.points[*].t", contains(at("10:00"), at("12:00"))))
                // Hours 10 and 11, all farms: 22 x 1500 + 13 x 3000 + 24 x 2000 = 120,000 kW over 24 slots.
                .andExpect(jsonPath("$.points[0].avgPowerKw").value(5000.0));
    }

    @Test
    void aFarmsTurbinesArePagedWithFiguresForTheRange() throws Exception {
        api("/farms/FARM91/turbines" + MORNING + "&page=0&size=1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].code").value("TURB901"))
                .andExpect(jsonPath("$.items[0].ratedPowerKw").value(3000.0))
                .andExpect(jsonPath("$.items[0].status").value("CRITICAL"))
                .andExpect(jsonPath("$.items[0].latest.ts").value(at("12:00")))
                .andExpect(jsonPath("$.items[0].latest.powerKw").value(1500.0))
                .andExpect(jsonPath("$.items[0].capacityFactor").value(0.5))
                .andExpect(jsonPath("$.items[0].completeness").value(0.92))        // 23 / 25
                .andExpect(jsonPath("$.items[0].anomalyCount").value(1));

        api("/farms/FARM91/turbines" + MORNING + "&page=1&size=1")
                .andExpect(jsonPath("$.items[0].code").value("TURB902"))
                .andExpect(jsonPath("$.items[0].status").value("WARNING"))         // not reporting
                .andExpect(jsonPath("$.items[0].latest.ts").value(at("11:00")))
                .andExpect(jsonPath("$.items[0].completeness").value(0.52))        // 13 / 25
                .andExpect(jsonPath("$.items[0].anomalyCount").value(3));
    }

    @Test
    void theFleetTreeListsEveryTurbineWithItsStatus() throws Exception {
        api("/fleet/tree")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("FARM91", "FARM92")))
                .andExpect(jsonPath("$[0].status").value("CRITICAL"))
                .andExpect(jsonPath("$[0].turbines[*].code", contains("TURB901", "TURB902")))
                .andExpect(jsonPath("$[0].turbines[*].status", contains("CRITICAL", "WARNING")))
                .andExpect(jsonPath("$[1].status").value("OK"))
                .andExpect(jsonPath("$[1].turbines[*].status", contains("OK")));
    }

    @Test
    void unknownFarmIsNotFoundAndBadRangesAreRejected() throws Exception {
        api("/farms/NOPE" + MORNING)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No farm with code NOPE"));
        api("/farms/NOPE/turbines" + MORNING).andExpect(status().isNotFound());
        api("/farms/NOPE/series" + MORNING).andExpect(status().isNotFound());

        api("/fleet/summary?from=" + at("12:00") + "&to=" + at("10:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        api("/fleet/summary?from=" + at("12:00") + "&to=" + at("12:00")).andExpect(status().isBadRequest());
        api("/fleet/summary?to=" + at("12:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Parameter 'from' is required"));
        api("/farms?from=yesterday&to=" + at("12:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        api("/fleet/series" + MORNING + "&maxPoints=0").andExpect(status().isBadRequest());
        api("/farms/FARM91/turbines" + MORNING + "&size=501").andExpect(status().isBadRequest());
    }

    @Test
    void everyEndpointNeedsTheApiKey() throws Exception {
        for (String path : new String[] {"/fleet/status", "/fleet/summary" + MORNING, "/fleet/series" + MORNING,
                "/fleet/tree", "/farms" + MORNING, "/farms/FARM91" + MORNING, "/farms/FARM91/series" + MORNING,
                "/farms/FARM91/turbines" + MORNING, "/turbines/TURB901", "/turbines/TURB901/series" + MORNING,
                "/turbines/TURB901/readings" + MORNING, "/turbines/TURB901/readings.csv" + MORNING,
                "/anomalies" + MORNING, "/anomalies/summary" + MORNING, "/anomalies.csv" + MORNING}) {
            mvc.perform(get("/api/v1" + path)).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/v1" + path).header("X-API-Key", "wrong")).andExpect(status().isUnauthorized());
            api(path).andExpect(status().isOk());
        }
    }
}
