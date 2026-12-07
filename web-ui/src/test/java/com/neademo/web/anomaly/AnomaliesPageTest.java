package com.neademo.web.anomaly;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.neademo.web.anomaly.AnomalyApi.AnomalyPage;
import com.neademo.web.anomaly.AnomalyApi.AnomalySummary;
import com.neademo.web.api.ApiClient;
import com.neademo.web.api.ApiException;
import com.neademo.web.api.FleetStatus;
import com.neademo.web.shell.HelpText;
import com.neademo.web.turbine.TurbineApi.TreeFarm;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The Anomalies page against a mocked ApiClient: what it shows, and what it asks the API for. */
@SpringBootTest
@AutoConfigureMockMvc
class AnomaliesPageTest {

    static final Anomaly OVERHEAT = new Anomaly(991, "TURB014", "FARM02", "High Plains", "GEARBOX_OVERHEAT", "CRITICAL",
            Instant.parse("2026-06-29T20:15:00Z"), Instant.parse("2026-06-29T20:25:00Z"), 15, 3,
            126.5, "°C", null, "Gearbox at 126.5 °C (limit 105 °C)");
    static final Anomaly SPIKE = new Anomaly(990, "TURB001", "FARM01", "Prairie Ridge", "PITCH_SPIKE", "WARNING",
            Instant.parse("2026-06-29T19:00:00Z"), Instant.parse("2026-06-29T19:00:00Z"), 5, 1,
            38.6, "°", null, "Blade pitch at 38.6° (limit 20°)");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ApiClient api;

    @BeforeEach
    void apiIsUp() {
        when(api.fleetStatus()).thenReturn(new FleetStatus(true, Instant.parse("2026-06-29T23:55:00Z"),
                Instant.parse("2026-04-01T00:00:00Z"), 10, 316, 309, new FleetStatus.Thresholds(105, 20, 6)));
        when(api.get(eq("/fleet/tree"), any(), any(ParameterizedTypeReference.class)))
                .thenReturn(List.of(new TreeFarm("FARM01", "Prairie Ridge", "OK", List.of()),
                        new TreeFarm("FARM02", "High Plains", "CRITICAL", List.of())));
        when(api.get(eq("/anomalies/summary"), any(), eq(AnomalySummary.class)))
                .thenReturn(new AnomalySummary(240, Map.of("CRITICAL", 160, "WARNING", 80),
                        Map.of("GEARBOX_OVERHEAT", 80, "ZERO_OUTPUT_IN_WIND", 80, "PITCH_SPIKE", 80)));
        when(api.get(eq("/anomalies"), any(), eq(AnomalyPage.class)))
                .thenReturn(new AnomalyPage(List.of(OVERHEAT, SPIKE), "cursor/2"));
    }

    @Test
    void showsSummaryAndEvents() throws Exception {
        mvc.perform(get("/anomalies").param("range", "7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">240<")))               // total in the summary strip
                .andExpect(content().string(containsString("Gearbox overheat")))
                .andExpect(content().string(containsString("126.5 °C")))            // peak with its unit
                .andExpect(content().string(containsString("38.6°")))
                .andExpect(content().string(containsString("15 min")))
                .andExpect(content().string(containsString("Gearbox at 126.5 °C (limit 105 °C)")))
                .andExpect(content().string(containsString("severity-critical")))
                // links keep the time range
                .andExpect(content().string(containsString("href=\"/turbines/TURB014?range=7d\"")))
                .andExpect(content().string(containsString("href=\"/farms/FARM02?range=7d\"")))
                // the next page is a link carrying the API's cursor, encoded
                .andExpect(content().string(containsString("href=\"/anomalies?range=7d&amp;cursor=cursor%2F2\"")));
    }

    @Test
    void explainsEveryFigureAndTheJargonColumns() throws Exception {
        FleetStatus.Thresholds limits = new FleetStatus.Thresholds(105, 20, 6);
        String html = mvc.perform(get("/anomalies").param("range", "7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // the summary strip: total, the two severities, and each type with the API's limit in its rule
        assertThat(html).contains("aria-label=\"Help: Anomalies\"", "aria-label=\"Help: Critical\"",
                "aria-label=\"Help: Warning\"", "aria-label=\"Help: Gearbox overheating\"",
                "aria-label=\"Help: Zero output in wind\"", "aria-label=\"Help: Blade pitch spike\"");
        assertThat(html).contains(HelpText.gearboxOverheat(limits), HelpText.pitchSpike(limits),
                HelpText.zeroOutput(limits));
        // table headings
        assertThat(html).contains(HelpText.SEVERITY, HelpText.anomalyTypes(limits), HelpText.ANOMALY_DURATION,
                HelpText.ANOMALY_PEAK);
    }

    @Test
    void filtersReachTheApiTheExportLinkAndTheNextPageLink() throws Exception {
        mvc.perform(get("/anomalies").param("range", "7d").param("farm", "FARM02").param("turbine", "turb014")
                        .param("type", "GEARBOX_OVERHEAT").param("severity", "CRITICAL").param("cursor", "abc")
                        .with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/ui/data/anomalies.csv?from=2026-06-23T00:00:00Z"
                        + "&amp;to=2026-06-30T00:00:00Z&amp;farm=FARM02&amp;turbine=TURB014"
                        + "&amp;type=GEARBOX_OVERHEAT&amp;severity=CRITICAL\"")))
                .andExpect(content().string(containsString("href=\"/anomalies?range=7d&amp;farm=FARM02&amp;turbine=TURB014"
                        + "&amp;type=GEARBOX_OVERHEAT&amp;severity=CRITICAL&amp;cursor=cursor%2F2\"")))
                // the filter controls show what is chosen
                .andExpect(content().string(containsString("value=\"FARM02\" selected")))
                .andExpect(content().string(containsString("value=\"TURB014\"")));

        Map<String, Object> listParams = paramsSentTo("/anomalies", AnomalyPage.class);
        assertThat(listParams).containsEntry("farm", "FARM02").containsEntry("turbine", "TURB014")
                .containsEntry("type", "GEARBOX_OVERHEAT").containsEntry("severity", "CRITICAL")
                .containsEntry("cursor", "abc").containsEntry("limit", 50)
                .containsEntry("from", Instant.parse("2026-06-23T00:00:00Z"))
                .containsEntry("to", Instant.parse("2026-06-30T00:00:00Z"));

        // The summary endpoint takes only the farm and turbine filters.
        Map<String, Object> summaryParams = paramsSentTo("/anomalies/summary", AnomalySummary.class);
        assertThat(summaryParams).containsEntry("farm", "FARM02").containsEntry("turbine", "TURB014")
                .doesNotContainKeys("type", "severity", "cursor");
    }

    @Test
    void noMatchesIsAnEmptyTableNotAnError() throws Exception {
        when(api.get(eq("/anomalies"), any(), eq(AnomalyPage.class))).thenReturn(new AnomalyPage(List.of(), null));

        mvc.perform(get("/anomalies").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No anomalies match in this range.")))
                .andExpect(content().string(not(containsString("id=\"loadMore\""))));
    }

    @Test
    void apiDownStillRendersThePageWithAMessage() throws Exception {
        when(api.fleetStatus()).thenReturn(FleetStatus.unavailable());
        ApiException down = new ApiException(0, "connection refused", null);
        when(api.get(any(), any(), any(Class.class))).thenThrow(down);
        when(api.get(any(), any(), any(ParameterizedTypeReference.class))).thenThrow(down);

        mvc.perform(get("/anomalies").param("range", "7d").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Anomalies cannot be shown")))
                .andExpect(content().string(containsString("The API is unavailable")))
                .andExpect(content().string(containsString("name=\"severity\"")));   // the filter bar is still there
    }

    @Test
    void unknownTurbineFilterIsExplained() throws Exception {
        when(api.get(eq("/anomalies/summary"), any(), eq(AnomalySummary.class)))
                .thenThrow(new ApiException(404, "No turbine with code NOPE", null));

        mvc.perform(get("/anomalies").param("turbine", "NOPE").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No farm or turbine has the code given in the filters.")));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> paramsSentTo(String path, Class<?> type) {
        ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(api).get(eq(path), params.capture(), eq(type));
        return params.getValue();
    }
}
