package com.neademo.web.turbine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.neademo.web.anomaly.Anomaly;
import com.neademo.web.anomaly.AnomalyApi.AnomalyPage;
import com.neademo.web.anomaly.AnomalyApi.AnomalySummary;
import com.neademo.web.api.ApiClient;
import com.neademo.web.api.ApiException;
import com.neademo.web.api.FleetStatus;
import com.neademo.web.shell.HelpText;
import com.neademo.web.turbine.TurbineApi.Latest;
import com.neademo.web.turbine.TurbineApi.Reading;
import com.neademo.web.turbine.TurbineApi.ReadingPage;
import com.neademo.web.turbine.TurbineApi.TreeFarm;
import com.neademo.web.turbine.TurbineApi.TreeTurbine;
import com.neademo.web.turbine.TurbineApi.Turbine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The turbine drill-down against a mocked ApiClient. (The charts are drawn in the browser.) */
@SpringBootTest
@AutoConfigureMockMvc
class TurbinePageTest {

    static final Instant DATA_THROUGH = Instant.parse("2026-06-29T23:55:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ApiClient api;

    @BeforeEach
    void apiIsUp() {
        when(api.fleetStatus()).thenReturn(new FleetStatus(true, DATA_THROUGH, Instant.parse("2026-04-01T00:00:00Z"),
                10, 316, 309, new FleetStatus.Thresholds(105, 20, 6)));
        when(api.get(eq("/turbines/TURB014"), any(), eq(Turbine.class)))
                .thenReturn(new Turbine("TURB014", "FARM02", "High Plains", 3500.0, "CRITICAL",
                        new Latest(DATA_THROUGH, DATA_THROUGH.plusSeconds(18 * 60), 2402.1, 8.9, 13.6, 3.1, 126.4)));
        when(api.get(eq("/fleet/tree"), any(), any(ParameterizedTypeReference.class)))
                .thenReturn(List.of(
                        new TreeFarm("FARM01", "Prairie Ridge", "OK", List.of(new TreeTurbine("TURB001", "OK"))),
                        new TreeFarm("FARM02", "High Plains", "CRITICAL",
                                List.of(new TreeTurbine("TURB014", "CRITICAL"), new TreeTurbine("TURB015", "WARNING")))));
        when(api.get(eq("/anomalies"), any(), eq(AnomalyPage.class)))
                .thenReturn(new AnomalyPage(List.of(new Anomaly(991, "TURB014", "FARM02", "High Plains",
                        "GEARBOX_OVERHEAT", "CRITICAL", Instant.parse("2026-06-29T23:45:00Z"), DATA_THROUGH, 15, 3,
                        126.4, "°C", null, "Gearbox at 126.4 °C (limit 105 °C)")), null));
        when(api.get(eq("/anomalies/summary"), any(), eq(AnomalySummary.class)))
                .thenReturn(new AnomalySummary(1, Map.of("CRITICAL", 1), Map.of("GEARBOX_OVERHEAT", 1)));
        when(api.get(eq("/turbines/TURB014/readings"), any(), eq(ReadingPage.class)))
                .thenReturn(new ReadingPage(List.of(
                        reading("2026-06-29T23:55:00Z", 18, 126.4, List.of("GEARBOX_OVERHEAT")),
                        // 23:50 and 23:45 were never received
                        reading("2026-06-29T23:40:00Z", 2, 82.0, List.of())), "2026-06-29T23:40:00Z"));
    }

    static Reading reading(String ts, int delayMinutes, double gearboxTempC, List<String> anomalyTypes) {
        Instant measured = Instant.parse(ts);
        return new Reading(measured, measured.plusSeconds(delayMinutes * 60L), delayMinutes, delayMinutes >= 7,
                2402.1, 2390.0, 8.9, 13.6, 3.1, gearboxTempC, anomalyTypes);
    }

    @Test
    void showsHeaderLatestReadingAnomaliesAndReadings() throws Exception {
        mvc.perform(get("/turbines/TURB014").param("range", "7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                // header
                .andExpect(content().string(containsString("status-critical")))
                .andExpect(content().string(containsString("3,500 kW")))
                .andExpect(content().string(containsString("2026-06-29 23:55 UTC")))
                .andExpect(content().string(containsString("18 min")))
                .andExpect(content().string(containsString("ABOVE limit 105 °C")))
                // what turbine.js needs for the charts
                .andExpect(content().string(containsString("data-code=\"TURB014\"")))
                .andExpect(content().string(containsString("data-rated-kw=\"3500.0\"")))
                .andExpect(content().string(containsString("data-gearbox-limit=\"105.0\"")))
                .andExpect(content().string(containsString("data-pitch-limit=\"20.0\"")))
                // anomalies of this turbine
                .andExpect(content().string(containsString("Gearbox at 126.4 °C (limit 105 °C)")))
                // readings: values, the late flag, the anomaly flag, and the gap shown as a row
                .andExpect(content().string(containsString("2,402.1")))
                .andExpect(content().string(containsString("flag-late")))
                .andExpect(content().string(containsString("row-anomaly")))
                .andExpect(content().string(containsString("No reading received · 2 in a row")))
                .andExpect(content().string(containsString("data-cursor=\"2026-06-29T23:40:00Z\"")))
                .andExpect(content().string(containsString("Load older")));
    }

    @Test
    void explainsTheLatestValuesTheChartsAndTheReadingsTable() throws Exception {
        FleetStatus.Thresholds limits = new FleetStatus.Thresholds(105, 20, 6);
        String html = mvc.perform(get("/turbines/TURB014").param("range", "7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // the five latest values
        assertThat(html).contains("aria-label=\"Help: Power\"", "aria-label=\"Help: Wind speed\"",
                "aria-label=\"Help: Rotor speed\"", "aria-label=\"Help: Blade pitch\"",
                "aria-label=\"Help: Gearbox temperature\"");
        assertThat(html).contains(HelpText.POWER, HelpText.WIND_SPEED, HelpText.ROTOR_SPEED,
                HelpText.bladePitch(limits), HelpText.gearboxTemperature(limits));
        // charts, fleet tree and readings table
        assertThat(html).contains(HelpText.RESOLUTION, HelpText.EXPECTED_POWER, HelpText.RATED_LINE,
                HelpText.BUCKET_MAXIMUM, HelpText.anomalyBand(limits), HelpText.STATUS, HelpText.DELAY, HelpText.FLAGS);
        // the gap row has a marker, and turbine.js gets the same text for the rows it adds
        assertThat(html).contains("aria-label=\"Help: No reading received\"")
                .contains("data-help-gap=\"" + HelpText.NO_READING + "\"");
    }

    @Test
    void linksCarryTheTimeRange() throws Exception {
        mvc.perform(get("/turbines/TURB014").param("range", "7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/farms/FARM02?range=7d\"")))
                .andExpect(content().string(containsString("href=\"/turbines/TURB015?range=7d\"")))      // tree
                .andExpect(content().string(containsString("href=\"/anomalies?range=7d&amp;turbine=TURB014\"")))
                .andExpect(content().string(containsString("href=\"/ui/data/turbines/TURB014/readings.csv"
                        + "?from=2026-06-23T00:00:00Z&amp;to=2026-06-30T00:00:00Z\"")));
    }

    @Test
    void treeHighlightsTheTurbineAndOpensItsFarm() throws Exception {
        String html = mvc.perform(get("/turbines/TURB014").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("<details class=\"tree-farm\" data-name=\"high plains farm02\" open=\"open\">");
        assertThat(html).contains("<details class=\"tree-farm\" data-name=\"prairie ridge farm01\">");
        assertThat(html).containsPattern("class=\"tree-turbine current\" href=\"/turbines/TURB014\\?range=24h\"\\s+aria-current=\"page\"");
    }

    @Test
    void turbineWithoutReadingsRendersDashesAndEmptyStates() throws Exception {
        when(api.get(eq("/turbines/TURB014"), any(), eq(Turbine.class)))
                .thenReturn(new Turbine("TURB014", "FARM02", "High Plains", 3500.0, "WARNING", null));
        when(api.get(eq("/anomalies"), any(), eq(AnomalyPage.class))).thenReturn(new AnomalyPage(List.of(), null));
        when(api.get(eq("/anomalies/summary"), any(), eq(AnomalySummary.class)))
                .thenReturn(new AnomalySummary(0, Map.of(), Map.of()));
        when(api.get(eq("/turbines/TURB014/readings"), any(), eq(ReadingPage.class)))
                .thenReturn(new ReadingPage(List.of(), null));

        mvc.perform(get("/turbines/TURB014").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No readings received yet")))
                .andExpect(content().string(containsString("<span>–</span>")))
                .andExpect(content().string(containsString("No anomalies detected for this turbine in this range.")))
                .andExpect(content().string(containsString("No readings were received from this turbine in this range.")));
    }

    @Test
    void unknownTurbineIsTheNotFoundPage() throws Exception {
        when(api.get(eq("/turbines/NOPE"), any(), eq(Turbine.class)))
                .thenThrow(new ApiException(404, "No turbine with code NOPE", null));

        mvc.perform(get("/turbines/NOPE").param("range", "7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not found")))
                .andExpect(content().string(containsString("href=\"/farms?range=7d\"")));
    }

    @Test
    void landingPageShowsTheTreeWithNothingSelected() throws Exception {
        String html = mvc.perform(get("/turbines?range=7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Select a turbine");
        assertThat(html).contains("href=\"/turbines/TURB014?range=7d\"");
        assertThat(html).doesNotContainPattern("class=\"tree-farm\"[^>]*open=");   // no farm is opened
        assertThat(html).doesNotContain("tree-turbine current");
        assertThat(html).containsPattern("aria-current=\"page\"[^>]*>Turbines<");   // the Turbines nav link is highlighted
    }

    @Test
    void landingPageStillRendersWhenTheApiIsDown() throws Exception {
        when(api.fleetStatus()).thenReturn(FleetStatus.unavailable());
        when(api.get(any(), any(), any(ParameterizedTypeReference.class)))
                .thenThrow(new ApiException(0, "connection refused", null));
        when(api.get(any(), any(), any(Class.class))).thenThrow(new ApiException(0, "connection refused", null));

        mvc.perform(get("/turbines").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The fleet tree could not be loaded.")));
    }

    @Test
    void apiDownIsTheUnavailablePage() throws Exception {
        when(api.fleetStatus()).thenReturn(FleetStatus.unavailable());
        when(api.get(any(), any(), any(Class.class))).thenThrow(new ApiException(0, "connection refused", null));

        mvc.perform(get("/turbines/TURB014").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(containsString("API unavailable")));
    }

    @Test
    void readingRowsCountTheMissingSlotsBetweenReadings() {
        List<ReadingRow> rows = ReadingRow.of(List.of(
                reading("2026-06-29T23:55:00Z", 2, 82.0, List.of()),
                reading("2026-06-29T23:50:00Z", 2, 82.0, List.of()),
                reading("2026-06-29T23:35:00Z", 2, 82.0, List.of())));

        assertThat(rows).extracting(ReadingRow::missingAbove).containsExactly(0, 0, 2);
        assertThat(rows.get(2).newestMissingTs()).isEqualTo("2026-06-29T23:45:00Z");
    }
}
