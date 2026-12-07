package com.neademo.web.fleet;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import com.neademo.web.api.ApiClient;
import com.neademo.web.api.ApiException;
import com.neademo.web.api.FleetStatus;
import com.neademo.web.shell.HelpText;
import com.neademo.web.farm.FarmController;
import com.neademo.web.fleet.FleetApi.Anomaly;
import com.neademo.web.fleet.FleetApi.Farm;
import com.neademo.web.fleet.FleetApi.FleetSummary;
import com.neademo.web.fleet.FleetApi.Latest;
import com.neademo.web.fleet.FleetApi.Period;
import com.neademo.web.fleet.FleetApi.Turbine;
import com.neademo.web.fleet.FleetApi.TurbinePage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The fleet overview, the farm comparison and the farm page, with the API mocked:
 * each renders its data, keeps the time range in its links, shows missing figures as a
 * dash, and has an intentional answer when the API is down or the farm is unknown.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FleetPagesTest {

    static final Instant DATA_THROUGH = Instant.parse("2026-12-06T20:30:00Z");

    static final Period CURRENT = new Period(2538.8, 2547.6, 0.8413, 0.9743, 0.3983, 11.9, 28, 20);
    static final Period PREVIOUS = new Period(2400.0, 2410.0, 0.7228, 0.9783, 0.3976, 9.5, 30, 21);
    static final Period NO_DATA = new Period(null, null, null, null, null, null, 0, 0);

    static final Farm PRAIRIE = new Farm("FARM01", "Prairie Ridge", 41.25, -96.53, 36, 35, 126000.0,
            "CRITICAL", CURRENT, 0.7228);
    static final Farm SILENT = new Farm("FARM02", "High Plains", 39.75, -101.22, 42, 42, 141120.0,
            "OK", NO_DATA, null);

    static final FleetStatus.Thresholds LIMITS = new FleetStatus.Thresholds(105, 20, 6);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ApiClient api;

    @MockitoBean
    FleetApi fleetApi;

    @BeforeEach
    void apiIsUp() {
        when(api.fleetStatus()).thenReturn(new FleetStatus(true, DATA_THROUGH, Instant.parse("2026-06-06T20:00:00Z"),
                10, 316, 309, LIMITS));
        when(fleetApi.summary(any())).thenReturn(new FleetSummary("HOURLY", CURRENT, PREVIOUS));
        when(fleetApi.farms(any())).thenReturn(List.of(PRAIRIE, SILENT));
        when(fleetApi.farm(eq("FARM01"), any())).thenReturn(PRAIRIE);
        when(fleetApi.recentAnomalies(any(), anyInt())).thenReturn(List.of(new Anomaly(991, "TURB014", "FARM01",
                "Prairie Ridge", "GEARBOX_OVERHEAT", "CRITICAL", Instant.parse("2026-12-06T20:10:00Z"), 15,
                "Gearbox at 126.5 °C (limit 105 °C)")));
        when(fleetApi.turbines(eq("FARM01"), any(), anyInt(), anyInt()))
                .thenReturn(new TurbinePage(turbines(25), 0, 25, 36));
    }

    // ---- Fleet overview ----

    @Test
    void overviewShowsSummaryRankingAndAnomalies() throws Exception {
        page("/?range=7d")
                .andExpect(status().isOk())
                // summary strip, with change against the previous period
                .andExpect(content().string(containsString("2,539")))
                .andExpect(content().string(containsString("+11.9 pts vs previous 7d")))
                .andExpect(content().string(containsString("7 not reporting")))
                .andExpect(content().string(containsString("20 critical · 8 warning")))
                .andExpect(content().string(containsString("Late readings")))
                // ranking
                .andExpect(content().string(containsString("Capacity factor by farm")))
                .andExpect(content().string(containsString("84.1%")))
                // anomalies
                .andExpect(content().string(containsString("Gearbox overheating")))
                .andExpect(content().string(containsString("Gearbox at 126.5 °C (limit 105 °C)")))
                // chart containers for overview.js
                .andExpect(content().string(containsString("id=\"fleetTrendChart\"")))
                .andExpect(content().string(containsString("id=\"farmMap\"")));
    }

    @Test
    void overviewExplainsItsFiguresAndPanels() throws Exception {
        page("/?range=7d")
                // every figure of the summary strip has a marker
                .andExpect(content().string(containsString(helpMarker("Energy", HelpText.ENERGY))))
                .andExpect(content().string(containsString(helpMarker("Capacity factor", HelpText.CAPACITY_FACTOR))))
                .andExpect(content().string(containsString(helpMarker("Turbines reporting", HelpText.REPORTING))))
                .andExpect(content().string(containsString(helpMarker("Anomalies in range", HelpText.ANOMALIES_IN_RANGE))))
                .andExpect(content().string(containsString(helpMarker("Data completeness", HelpText.COMPLETENESS))))
                .andExpect(content().string(containsString(helpMarker("Late readings", HelpText.LATE_SHARE))))
                // panels and the anomalies table
                .andExpect(content().string(containsString(helpMarker("Fleet output vs expected from wind", HelpText.OUTPUT_TREND))))
                .andExpect(content().string(containsString(helpMarker("Farms by location", HelpText.FARM_MAP))))
                .andExpect(content().string(containsString(helpMarker("Status", HelpText.STATUS))))
                .andExpect(content().string(containsString(helpMarker("Previous period", HelpText.PREVIOUS_PERIOD_TICK))))
                .andExpect(content().string(containsString(helpMarker("Anomaly types", HelpText.anomalyTypes(LIMITS)))));
    }

    @Test
    void farmsTableExplainsItsColumns() throws Exception {
        page("/farms")
                .andExpect(content().string(containsString(helpMarker("Status", HelpText.STATUS))))
                .andExpect(content().string(containsString(helpMarker("Reporting", HelpText.REPORTING))))
                .andExpect(content().string(containsString(helpMarker("Rated MW", HelpText.RATED_POWER))))
                .andExpect(content().string(containsString(helpMarker("Capacity factor", HelpText.CAPACITY_FACTOR))))
                .andExpect(content().string(containsString(helpMarker("Completeness", HelpText.COMPLETENESS))))
                .andExpect(content().string(containsString(helpMarker("Late readings", HelpText.LATE_SHARE))));
    }

    @Test
    void farmPageExplainsItsFiguresAndColumns() throws Exception {
        page("/farms/FARM01?range=7d")
                .andExpect(content().string(containsString(helpMarker("Energy", HelpText.ENERGY_OF_EXPECTED))))
                .andExpect(content().string(containsString(helpMarker("Capacity factor", HelpText.CAPACITY_FACTOR))))
                .andExpect(content().string(containsString(helpMarker("Farm output vs expected from wind", HelpText.OUTPUT_TREND))))
                .andExpect(content().string(containsString(helpMarker("Blade pitch", HelpText.bladePitch(LIMITS)))))
                .andExpect(content().string(containsString(helpMarker("Gearbox temperature", HelpText.gearboxTemperature(LIMITS)))));
    }

    /** The marker as fragments/help.html renders it; Thymeleaf escapes quotes and apostrophes in the text. */
    static String helpMarker(String topic, String text) {
        return "aria-label=\"Help: " + topic + "\" data-bs-title=\""
                + text.replace("\"", "&quot;").replace("'", "&#39;") + "\"";
    }

    @Test
    void overviewLinksKeepTheTimeRange() throws Exception {
        page("/?range=7d")
                .andExpect(content().string(containsString("href=\"/farms/FARM01?range=7d\"")))
                .andExpect(content().string(containsString("href=\"/turbines/TURB014?range=7d\"")))
                .andExpect(content().string(containsString("href=\"/anomalies?range=7d\"")));
    }

    @Test
    void overviewSaysSoWhenThereAreNoAnomalies() throws Exception {
        when(fleetApi.recentAnomalies(any(), anyInt())).thenReturn(List.of());

        page("/").andExpect(status().isOk())
                .andExpect(content().string(containsString("No anomalies started in this range.")));
    }

    @Test
    void overviewRendersAMessageWhenTheApiIsDown() throws Exception {
        when(api.fleetStatus()).thenReturn(FleetStatus.unavailable());
        when(fleetApi.summary(any())).thenThrow(new ApiException(0, "connection refused", null));

        page("/?range=7d")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("API unavailable")))
                .andExpect(content().string(containsString("Fleet data could not be loaded")))
                .andExpect(content().string(containsString("href=\"/farms?range=7d\"")))
                .andExpect(content().string(not(containsString("id=\"fleetTrendChart\""))));
    }

    // ---- Farm comparison ----

    @Test
    void farmsTableHasARowPerFarmWithLinksThatKeepTheRange() throws Exception {
        page("/farms?range=30d")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Prairie Ridge")))
                .andExpect(content().string(containsString("35 / 36")))
                .andExpect(content().string(containsString("+11.9 pts")))
                .andExpect(content().string(containsString("97.4%")))    // completeness
                .andExpect(content().string(containsString("39.8%")))    // late share
                .andExpect(content().string(containsString("href=\"/farms/FARM01?range=30d\"")))
                .andExpect(content().string(containsString("href=\"/anomalies?range=30d&amp;farm=FARM01\"")));
    }

    @Test
    void farmWithoutDataShowsDashesNotZeros() throws Exception {
        when(fleetApi.farms(any())).thenReturn(List.of(SILENT));

        page("/farms")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("High Plains")))
                .andExpect(content().string(containsString("<span class=\"cf-value\">–</span>")))
                .andExpect(content().string(not(containsString("0.0%"))));
    }

    @Test
    void farmsRendersAMessageWhenTheApiIsDown() throws Exception {
        when(fleetApi.farms(any())).thenThrow(new ApiException(0, "connection refused", null));

        page("/farms")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Farm data could not be loaded")));
    }

    // ---- Farm page ----

    @Test
    void farmPageShowsSummaryAndTurbines() throws Exception {
        page("/farms/FARM01?range=7d")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Prairie Ridge")))
                .andExpect(content().string(containsString("126.0")))                    // MW rated
                .andExpect(content().string(containsString("+11.9 pts vs previous 7d")))
                .andExpect(content().string(containsString("1 not reporting")))
                .andExpect(content().string(containsString("data-farm-code=\"FARM01\"")))
                .andExpect(content().string(containsString("href=\"/turbines/TURB001?range=7d\"")))
                .andExpect(content().string(containsString("2026-12-06 20:30")))
                // TURB002 last reported long before the end of the data; TURB003 never did
                .andExpect(content().string(containsString("not reporting\n")))
                .andExpect(content().string(containsString("no readings")));
    }

    @Test
    void farmPagePagesItsTurbines() throws Exception {
        page("/farms/FARM01?range=7d")
                .andExpect(content().string(containsString("1–25 of 36")))
                .andExpect(content().string(containsString("href=\"/farms/FARM01?range=7d&amp;page=1\"")));

        when(fleetApi.turbines(eq("FARM01"), any(), eq(1), anyInt()))
                .thenReturn(new TurbinePage(turbines(11), 1, 25, 36));

        page("/farms/FARM01?range=7d&page=1")
                .andExpect(content().string(containsString("26–36 of 36")))
                .andExpect(content().string(containsString("href=\"/farms/FARM01?range=7d&amp;page=0\"")))
                .andExpect(content().string(not(containsString("page=2"))));
        verify(fleetApi).turbines(eq("FARM01"), any(), eq(1), eq(FarmController.PAGE_SIZE));
    }

    @Test
    void unknownFarmIsANotFoundPage() throws Exception {
        when(fleetApi.farm(eq("NOPE"), any())).thenThrow(new ApiException(404, "No farm with code NOPE", null));

        page("/farms/NOPE")
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not found")));
    }

    @Test
    void farmPageIsTheUnavailablePageWhenTheApiIsDown() throws Exception {
        when(fleetApi.farm(any(), any())).thenThrow(new ApiException(0, "connection refused", null));

        page("/farms/FARM01?range=7d")
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(containsString("API unavailable")))
                .andExpect(content().string(containsString("href=\"/farms/FARM01?range=7d\"")));
    }

    private ResultActions page(String url) throws Exception {
        return mvc.perform(get(url).with(user("operator").roles("OPERATOR")));
    }

    /** TURB001 is healthy, TURB002 stopped reporting two hours ago, TURB003 has no readings; the rest are healthy. */
    private static List<Turbine> turbines(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> {
            Instant ts = i == 2 ? DATA_THROUGH.minusSeconds(7200) : DATA_THROUGH;
            Latest latest = i == 3 ? null : new Latest(ts, 2118.1, 7.7, 12.7, 4.1, 82.1);
            return new Turbine(String.format("TURB%03d", i), 3500.0, i == 1 ? "OK" : "WARNING", latest,
                    i == 3 ? null : 0.8351, i == 3 ? null : 0.9831, 0);
        }).toList();
    }
}
