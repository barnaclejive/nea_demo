package com.neademo.api.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** Which table answers a request, and how the data's end limits what is "due". No database needed. */
class ResolutionTest {

    private static TimeRange range(String from, String to) {
        return new TimeRange(Instant.parse(from), Instant.parse(to));
    }

    @Test
    void farmFiguresUseHourlyRollupsUpToFourteenDaysThenDaily() {
        assertThat(Resolution.forFarms(range("2040-03-01T00:00:00Z", "2040-03-02T00:00:00Z"))).isEqualTo(Resolution.HOURLY);
        assertThat(Resolution.forFarms(range("2040-03-01T00:00:00Z", "2040-03-15T00:00:00Z"))).isEqualTo(Resolution.HOURLY);
        assertThat(Resolution.forFarms(range("2040-03-01T00:00:00Z", "2040-03-15T00:05:00Z"))).isEqualTo(Resolution.DAILY);
    }

    @Test
    void turbineChartsUseTheFinestResolutionThatFitsInMaxPoints() {
        // 50 hours is exactly 600 five-minute readings.
        assertThat(Resolution.forTurbine(range("2040-03-01T00:00:00Z", "2040-03-03T02:00:00Z"), 600)).isEqualTo(Resolution.RAW);
        assertThat(Resolution.forTurbine(range("2040-03-01T00:00:00Z", "2040-03-03T02:05:00Z"), 600)).isEqualTo(Resolution.HOURLY);
        // 25 days is exactly 600 hours.
        assertThat(Resolution.forTurbine(range("2040-03-01T00:00:00Z", "2040-03-26T00:00:00Z"), 600)).isEqualTo(Resolution.HOURLY);
        assertThat(Resolution.forTurbine(range("2040-03-01T00:00:00Z", "2040-03-26T01:00:00Z"), 600)).isEqualTo(Resolution.DAILY);
        // Nothing coarser than daily exists, so it is the answer even when it gives more points than asked.
        assertThat(Resolution.forTurbine(range("2040-01-01T00:00:00Z", "2040-07-01T00:00:00Z"), 100)).isEqualTo(Resolution.DAILY);
    }

    @Test
    void rangesAreWidenedToWholeBuckets() {
        TimeRange asked = range("2040-03-10T10:20:00Z", "2040-03-10T12:05:00Z");
        assertThat(Resolution.HOURLY.widen(asked)).isEqualTo(range("2040-03-10T10:00:00Z", "2040-03-10T13:00:00Z"));
        assertThat(Resolution.DAILY.widen(asked)).isEqualTo(range("2040-03-10T00:00:00Z", "2040-03-11T00:00:00Z"));
        assertThat(Resolution.RAW.widen(asked)).isEqualTo(asked);
    }

    @Test
    void readingsAreOnlyDueWhereTheDataReaches() {
        DataSpan span = new DataSpan(Instant.parse("2040-03-10T08:00:00Z"), Instant.parse("2040-03-10T12:00:00Z"));
        // A full hour owes 12 readings.
        assertThat(span.dueSlots(Instant.parse("2040-03-10T10:00:00Z"), Instant.parse("2040-03-10T11:00:00Z"))).isEqualTo(12);
        // The hour the data ends in owes only the 12:00 reading so far.
        assertThat(span.dueSlots(Instant.parse("2040-03-10T12:00:00Z"), Instant.parse("2040-03-10T13:00:00Z"))).isEqualTo(1);
        // Before the data begins and after it ends, nothing is owed.
        assertThat(span.dueSlots(Instant.parse("2040-03-10T06:00:00Z"), Instant.parse("2040-03-10T09:00:00Z"))).isEqualTo(12);
        assertThat(span.dueSlots(Instant.parse("2040-03-10T13:00:00Z"), Instant.parse("2040-03-10T14:00:00Z"))).isZero();
        assertThat(new DataSpan(null, null).dueSlots(Instant.parse("2040-03-10T10:00:00Z"), Instant.parse("2040-03-10T11:00:00Z"))).isZero();
    }
}
