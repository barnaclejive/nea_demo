package com.neademo.web.shell;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class TimeRangeTest {

    /** The newest reading in the data, and a wall clock that is deliberately far from it. */
    static final Instant DATA_THROUGH = Instant.parse("2026-06-29T23:55:00Z");
    static final Instant NOW = Instant.parse("2026-12-06T10:02:17Z");

    @Test
    void presetEndsAtTheEndOfTheDataNotAtTheWallClock() {
        TimeRange range = TimeRange.resolve("7d", null, null, DATA_THROUGH, NOW);

        // 23:55 is the last reading, so the exclusive end is the next 5-minute mark.
        assertThat(range.to()).isEqualTo("2026-06-30T00:00:00Z");
        assertThat(range.from()).isEqualTo("2026-06-23T00:00:00Z");
        assertThat(range.preset()).isEqualTo("7d");
        assertThat(range.label()).isEqualTo("Last 7 days");
        assertThat(range.query()).isEqualTo("range=7d");
        assertThat(range.apiQuery()).isEqualTo("from=2026-06-23T00:00:00Z&to=2026-06-30T00:00:00Z");
        assertThat(range.custom()).isFalse();
    }

    @Test
    void endIsRoundedUpToTheNextFiveMinutes() {
        Instant midSlot = Instant.parse("2026-06-29T23:52:10Z");

        assertThat(TimeRange.resolve("6h", null, null, midSlot, NOW).to()).isEqualTo("2026-06-29T23:55:00Z");
    }

    @Test
    void everyPresetHasItsLength() {
        assertThat(TimeRange.resolve("6h", null, null, DATA_THROUGH, NOW).from()).isEqualTo("2026-06-29T18:00:00Z");
        assertThat(TimeRange.resolve("24h", null, null, DATA_THROUGH, NOW).from()).isEqualTo("2026-06-29T00:00:00Z");
        assertThat(TimeRange.resolve("30d", null, null, DATA_THROUGH, NOW).from()).isEqualTo("2026-05-31T00:00:00Z");
        assertThat(TimeRange.resolve("6m", null, null, DATA_THROUGH, NOW).from()).isEqualTo("2025-12-30T00:00:00Z");
    }

    @Test
    void defaultIsTheLast24Hours() {
        TimeRange range = TimeRange.resolve(null, null, null, DATA_THROUGH, NOW);

        assertThat(range.preset()).isEqualTo("24h");
        assertThat(range.length()).hasHours(24);
    }

    @Test
    void customRangeAcceptsInstantsAndFormInputValues() {
        TimeRange range = TimeRange.resolve(null, "2026-06-01T00:00:00Z", "2026-06-02T12:30", DATA_THROUGH, NOW);

        assertThat(range.preset()).isEqualTo("custom");
        assertThat(range.custom()).isTrue();
        assertThat(range.from()).isEqualTo("2026-06-01T00:00:00Z");
        assertThat(range.to()).isEqualTo("2026-06-02T12:30:00Z");
        assertThat(range.query()).isEqualTo("from=2026-06-01T00:00:00Z&to=2026-06-02T12:30:00Z");
        assertThat(range.fromInput()).isEqualTo("2026-06-01T00:00");
        assertThat(range.description()).isEqualTo("Jun 1 00:00 → Jun 2 12:30 UTC");
    }

    @Test
    void presetWinsOverFromAndToButRangeCustomDoesNot() {
        String from = "2026-06-01T00:00";
        String to = "2026-06-02T00:00";

        assertThat(TimeRange.resolve("6h", from, to, DATA_THROUGH, NOW).preset()).isEqualTo("6h");
        assertThat(TimeRange.resolve("custom", from, to, DATA_THROUGH, NOW).preset()).isEqualTo("custom");
    }

    @Test
    void invalidInputFallsBackToTheDefault() {
        assertThat(TimeRange.resolve("99x", null, null, DATA_THROUGH, NOW).preset()).isEqualTo("24h");
        assertThat(TimeRange.resolve(null, "yesterday", "today", DATA_THROUGH, NOW).preset()).isEqualTo("24h");
        assertThat(TimeRange.resolve(null, "2026-06-01T00:00:00Z", null, DATA_THROUGH, NOW).preset()).isEqualTo("24h");
        // to must be after from
        assertThat(TimeRange.resolve(null, "2026-06-02T00:00:00Z", "2026-06-01T00:00:00Z", DATA_THROUGH, NOW).preset())
                .isEqualTo("24h");
    }

    @Test
    void wallClockIsUsedWhenTheEndOfTheDataIsUnknown() {
        TimeRange range = TimeRange.resolve("24h", null, null, null, NOW);

        assertThat(range.to()).isEqualTo("2026-12-06T10:05:00Z");
        assertThat(range.from()).isEqualTo("2026-12-05T10:05:00Z");
    }
}
