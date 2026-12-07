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
import java.util.List;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;

/**
 * Anomaly endpoints against the fleet described in {@link FleetApiTest}: one
 * gearbox overheat on TURB901 (11:40) and three pitch spikes on TURB902
 * (10:10, 10:30, 10:50).
 */
class AnomalyApiTest extends FleetApiTest {

    private static final String ALL_DAY = "?from=" + at("00:00") + "&to=2040-03-11T00:00:00Z";

    @Test
    void listsEventsNewestFirstWithCodesAndDescriptions() throws Exception {
        api("/anomalies" + ALL_DAY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].startedAt", contains(at("11:40"), at("10:50"), at("10:30"), at("10:10"))))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()))
                .andExpect(jsonPath("$.items[0].turbineCode").value("TURB901"))
                .andExpect(jsonPath("$.items[0].farmCode").value("FARM91"))
                .andExpect(jsonPath("$.items[0].farmName").value("North Ridge"))
                .andExpect(jsonPath("$.items[0].type").value("GEARBOX_OVERHEAT"))
                .andExpect(jsonPath("$.items[0].severity").value("CRITICAL"))
                .andExpect(jsonPath("$.items[0].durationMinutes").value(15))
                .andExpect(jsonPath("$.items[1].turbineCode").value("TURB902"))
                .andExpect(jsonPath("$.items[1].type").value("PITCH_SPIKE"))
                .andExpect(jsonPath("$.items[1].severity").value("WARNING"))
                .andExpect(jsonPath("$.items[1].endedAt").value(at("10:50")))
                .andExpect(jsonPath("$.items[1].durationMinutes").value(5))
                .andExpect(jsonPath("$.items[1].readingCount").value(1))
                .andExpect(jsonPath("$.items[1].peakValue").value(44.0))
                .andExpect(jsonPath("$.items[1].peakUnit").value("°"))
                .andExpect(jsonPath("$.items[1].description").value("Blade pitch at 44.0° (limit 20°)"));
    }

    @Test
    void cursorPagingReturnsEveryEventExactlyOnce() throws Exception {
        List<Integer> ids = new ArrayList<>();
        List<Integer> pageSizes = new ArrayList<>();
        String cursor = null;
        do {
            String json = api("/anomalies" + ALL_DAY + "&limit=3" + (cursor == null ? "" : "&cursor=" + cursor))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            List<Integer> page = JsonPath.read(json, "$.items[*].id");
            ids.addAll(page);
            pageSizes.add(page.size());
            cursor = JsonPath.read(json, "$.nextCursor");
        } while (cursor != null);

        assertThat(pageSizes).containsExactly(3, 1);
        assertThat(ids).hasSize(4).doesNotHaveDuplicates();

        // A page that ends exactly on the last event has no next page.
        api("/anomalies" + ALL_DAY + "&limit=4").andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void filtersNarrowTheList() throws Exception {
        api("/anomalies" + ALL_DAY + "&farm=FARM91").andExpect(jsonPath("$.items", hasSize(4)));
        api("/anomalies" + ALL_DAY + "&farm=FARM92").andExpect(jsonPath("$.items", empty()));
        api("/anomalies" + ALL_DAY + "&turbine=TURB902").andExpect(jsonPath("$.items", hasSize(3)));
        api("/anomalies" + ALL_DAY + "&type=PITCH_SPIKE").andExpect(jsonPath("$.items", hasSize(3)));
        api("/anomalies" + ALL_DAY + "&type=ZERO_OUTPUT_IN_WIND").andExpect(jsonPath("$.items", empty()));
        api("/anomalies" + ALL_DAY + "&severity=CRITICAL")
                .andExpect(jsonPath("$.items[*].turbineCode", contains("TURB901")));
        api("/anomalies" + ALL_DAY + "&farm=FARM91&turbine=TURB902&type=PITCH_SPIKE&severity=WARNING&limit=2")
                .andExpect(jsonPath("$.items[*].startedAt", contains(at("10:50"), at("10:30"))));

        // The range selects on when an event started: 'from' inclusive, 'to' exclusive.
        api("/anomalies?from=" + at("10:30") + "&to=" + at("10:50"))
                .andExpect(jsonPath("$.items[*].startedAt", contains(at("10:30"))));
    }

    @Test
    void summaryCountsBySeverityAndType() throws Exception {
        api("/anomalies/summary" + ALL_DAY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.bySeverity.CRITICAL").value(1))
                .andExpect(jsonPath("$.bySeverity.WARNING").value(3))
                .andExpect(jsonPath("$.byType.GEARBOX_OVERHEAT").value(1))
                .andExpect(jsonPath("$.byType.PITCH_SPIKE").value(3))
                .andExpect(jsonPath("$.byType.ZERO_OUTPUT_IN_WIND").value(0));

        api("/anomalies/summary" + ALL_DAY + "&turbine=TURB902")
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.bySeverity.CRITICAL").value(0));
        api("/anomalies/summary" + ALL_DAY + "&farm=FARM92").andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void exportIsCsvNewestFirstWithTheSameFilters() throws Exception {
        String csv = api("/anomalies.csv" + ALL_DAY)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();

        List<String> lines = csv.lines().toList();
        assertThat(lines).hasSize(5);
        assertThat(lines.get(0)).startsWith("id,turbine,farm,farm_name,type,severity,started_at,ended_at,");
        assertThat(lines.get(1)).contains("TURB901,FARM91,North Ridge,GEARBOX_OVERHEAT,CRITICAL,"
                + "2040-03-10T11:40:00Z,2040-03-10T11:50:00Z,15,3,126.5,°C,,");
        assertThat(lines.get(4)).contains("2040-03-10T10:10:00Z");

        String filtered = api("/anomalies.csv" + ALL_DAY + "&severity=CRITICAL")
                .andReturn().getResponse().getContentAsString();
        assertThat(filtered.lines()).hasSize(2);
    }

    @Test
    void badParametersAreRejected() throws Exception {
        api("/anomalies?from=" + at("12:00") + "&to=" + at("10:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        api("/anomalies").andExpect(status().isBadRequest());
        api("/anomalies" + ALL_DAY + "&type=EXPLODED")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        api("/anomalies" + ALL_DAY + "&severity=MILD").andExpect(status().isBadRequest());
        api("/anomalies" + ALL_DAY + "&limit=501").andExpect(status().isBadRequest());
        api("/anomalies" + ALL_DAY + "&limit=0").andExpect(status().isBadRequest());
        api("/anomalies" + ALL_DAY + "&cursor=not-a-cursor").andExpect(status().isBadRequest());
        api("/anomalies/summary?from=" + at("12:00") + "&to=" + at("10:00")).andExpect(status().isBadRequest());

        api("/anomalies" + ALL_DAY + "&farm=NOPE")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        api("/anomalies.csv" + ALL_DAY + "&turbine=NOPE").andExpect(status().isNotFound());
    }
}
