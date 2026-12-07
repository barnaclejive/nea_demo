package com.neademo.web.shell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import com.neademo.web.api.ApiClient;
import com.neademo.web.api.ApiException;
import com.neademo.web.api.ApiStatus;
import com.neademo.web.api.FleetStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The shell as pages see it: the time range resolved from the URL for controller and
 * template, the filter bar with and without the API, and the error page. The API is mocked.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ShellPagesTest.SamplePage.class)
class ShellPagesTest {

    static final Instant DATA_THROUGH = Instant.parse("2026-06-29T23:55:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ApiClient api;

    @BeforeEach
    void apiIsUp() {
        when(api.fleetStatus()).thenReturn(new FleetStatus(true, DATA_THROUGH, Instant.parse("2026-04-01T00:00:00Z"),
                10, 316, 309, new FleetStatus.Thresholds(105, 20, 6)));
    }

    @Test
    void presetIsAnchoredToTheEndOfTheData() throws Exception {
        TimeRange range = rangeFor(get("/").param("range", "6h"));

        assertThat(range.preset()).isEqualTo("6h");
        assertThat(range.to()).isEqualTo("2026-06-30T00:00:00Z");
        assertThat(range.from()).isEqualTo("2026-06-29T18:00:00Z");
    }

    @Test
    void customRangeComesFromFromAndTo() throws Exception {
        TimeRange range = rangeFor(get("/").param("from", "2026-06-01T00:00:00Z").param("to", "2026-06-03T00:00:00Z"));

        assertThat(range.preset()).isEqualTo("custom");
        assertThat(range.length()).isEqualTo(Duration.ofDays(2));
    }

    @Test
    void invalidRangeFallsBackToTheDefault() throws Exception {
        assertThat(rangeFor(get("/").param("range", "forever")).preset()).isEqualTo("24h");
        assertThat(rangeFor(get("/").param("from", "x").param("to", "y")).preset()).isEqualTo("24h");
    }

    @Test
    void rangeStillResolvesWhenTheApiIsDown() throws Exception {
        when(api.fleetStatus()).thenReturn(FleetStatus.unavailable());

        TimeRange range = rangeFor(get("/").param("range", "7d"));

        assertThat(range.preset()).isEqualTo("7d");
        assertThat(range.to()).isAfter(Instant.now().minusSeconds(60)); // falls back to the wall clock
    }

    @Test
    void navigationAndFilterBarCarryTheRange() throws Exception {
        mvc.perform(get("/").param("range", "7d").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/farms?range=7d\"")))
                .andExpect(content().string(containsString("href=\"/anomalies?range=7d\"")))
                .andExpect(content().string(containsString("Last 7 days")))
                .andExpect(content().string(containsString("Jun 23 00:00 → Jun 30 00:00 UTC")))
                .andExpect(content().string(containsString("Jun 29 23:55 UTC")))
                .andExpect(content().string(containsString("turbines reporting")))
                .andExpect(content().string(containsString("name=\"range-from\" content=\"2026-06-23T00:00:00Z\"")));
    }

    @Test
    void filterBarSaysSoWhenTheApiIsDown() throws Exception {
        when(api.fleetStatus()).thenReturn(FleetStatus.unavailable());

        mvc.perform(get("/").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("API unavailable")))
                .andExpect(content().string(not(containsString("turbines reporting"))));
    }

    @Test
    void controllerGetsTheRangeAndPageFiltersJoinTheFilterBar() throws Exception {
        mvc.perform(get("/test/sample").param("range", "30d").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("controller saw 30d")))
                .andExpect(content().string(containsString("name=\"farm\"")))
                .andExpect(content().string(containsString("Farm: All (2)")));
    }

    @Test
    void statStripShowsAHelpMarkerOnlyForAFigureWithHelp() throws Exception {
        String html = mvc.perform(get("/test/stats").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("aria-label=\"Help: Capacity factor\"")
                .contains("data-bs-title=\"" + HelpText.CAPACITY_FACTOR + "\"");
        assertThat(html).contains("Plain figure").doesNotContain("Help: Plain figure");
        assertThat(html.split("class=\"help\"", -1)).hasSize(2); // exactly one marker
    }

    @Test
    void filterBarExplainsTheDataLine() throws Exception {
        mvc.perform(get("/").with(user("viewer").roles("VIEWER")))
                .andExpect(content().string(containsString("aria-label=\"Help: Data through and turbines reporting\"")));
    }

    @Test
    void uncaughtApiFailureBecomesAFriendlyPage() throws Exception {
        when(api.get(any(), any(), any(Class.class))).thenThrow(new ApiException(0, "connection refused", null));

        mvc.perform(get("/test/failing").param("range", "7d").with(user("admin").roles("ADMIN")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(containsString("API unavailable")))
                .andExpect(content().string(containsString("href=\"/farms?range=7d\"")));
    }

    @Test
    void unknownFarmOrTurbineBecomesNotFound() throws Exception {
        when(api.get(any(), any(), any(Class.class))).thenThrow(new ApiException(404, "no such turbine", null));

        mvc.perform(get("/test/failing").with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not found")));
    }

    @Test
    void statusPageShowsConnectivity() throws Exception {
        when(api.status()).thenReturn(ApiStatus.unreachable());

        mvc.perform(get("/status").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unreachable")));
    }

    private TimeRange rangeFor(MockHttpServletRequestBuilder request) throws Exception {
        return (TimeRange) mvc.perform(request.with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("timeRange"))
                .andReturn().getModelAndView().getModel().get("timeRange");
    }

    /** A page as a page author would write it: range as a parameter, filters in the filter bar's slot. */
    @Controller
    static class SamplePage {

        record Farm(String code, String name) {
        }

        private final ApiClient api;

        SamplePage(ApiClient api) {
            this.api = api;
        }

        @GetMapping("/test/sample")
        String sample(TimeRange range, FleetStatus fleet, Model model) {
            model.addAttribute("seen", "controller saw " + range.preset() + " with " + fleet.turbineCount() + " turbines");
            model.addAttribute("farms", java.util.List.of(new Farm("FARM01", "Great Divide"), new Farm("FARM02", "Blue Sky")));
            return "test-sample";
        }

        @GetMapping("/test/stats")
        String stats(Model model) {
            model.addAttribute("stats", java.util.List.of(
                    new Stat("Capacity factor", "67.1", "%", null, HelpText.CAPACITY_FACTOR),
                    new Stat("Plain figure", "12", null, null)));
            return "test-stats";
        }

        @GetMapping("/test/failing")
        String failing(TimeRange range) {
            api.get("/turbines/NOPE", range.apiParams(), Map.class);
            return "test-sample";
        }
    }
}
