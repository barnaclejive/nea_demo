package com.neademo.api.dataload;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import com.neademo.api.dataload.AnomalyDetector.Flagged;
import com.neademo.api.model.Anomaly;

import org.junit.jupiter.api.Test;

/** The event-grouping rules, tested without a database. */
class AnomalyGroupingTest {

    private static Instant at(String time) {
        return Instant.parse("2030-01-01T" + time + ":00Z");
    }

    private static Flagged overheat(int turbine, String time, double temp) {
        return new Flagged(turbine, 1, at(time), 2200, 10.7, 3.8, temp);
    }

    @Test
    void consecutiveReadingsBecomeOneEventWithItsPeak() {
        List<Anomaly> events = AnomalyDetector.groupIntoEvents(List.of(
                overheat(7, "03:20", 120.0), overheat(7, "03:25", 126.5), overheat(7, "03:30", 124.0)));

        assertThat(events).hasSize(1);
        Anomaly event = events.get(0);
        assertThat(event.getType()).isEqualTo(Anomaly.Type.GEARBOX_OVERHEAT);
        assertThat(event.getSeverity()).isEqualTo(Anomaly.Severity.CRITICAL);
        assertThat(event.getStartedAt()).isEqualTo(at("03:20"));
        assertThat(event.getEndedAt()).isEqualTo(at("03:30"));
        assertThat(event.getReadingCount()).isEqualTo(3);
        assertThat(event.getPeakValue()).isEqualByComparingTo("126.5");
    }

    @Test
    void oneMissingReadingDoesNotSplitAnEvent() {
        List<Anomaly> events = AnomalyDetector.groupIntoEvents(List.of(
                overheat(7, "03:20", 120.0), overheat(7, "03:30", 121.0)));

        assertThat(events).hasSize(1);
        assertThat(events.get(0).getReadingCount()).isEqualTo(2);
    }

    @Test
    void aLongerGapStartsANewEvent() {
        List<Anomaly> events = AnomalyDetector.groupIntoEvents(List.of(
                overheat(7, "03:20", 120.0), overheat(7, "03:35", 121.0)));

        assertThat(events).hasSize(2);
    }

    @Test
    void turbinesAreNeverMerged() {
        List<Anomaly> events = AnomalyDetector.groupIntoEvents(List.of(
                overheat(7, "03:20", 120.0), overheat(8, "03:25", 121.0)));

        assertThat(events).extracting(Anomaly::getTurbineId).containsExactly(7, 8);
    }

    @Test
    void zeroOutputNeedsWindAndRecordsIt() {
        Flagged calm = new Flagged(7, 1, at("05:00"), 0.0, 2.0, 6.5, 74.0);
        Flagged windy = new Flagged(7, 1, at("09:00"), 0.0, 14.4, 12.5, 68.0);

        List<Anomaly> events = AnomalyDetector.groupIntoEvents(List.of(calm, windy));

        assertThat(events).hasSize(1);
        assertThat(events.get(0).getType()).isEqualTo(Anomaly.Type.ZERO_OUTPUT_IN_WIND);
        assertThat(events.get(0).getContextValue()).isEqualByComparingTo("14.4");
    }

    @Test
    void aPitchSpikeIsAWarning() {
        Flagged spike = new Flagged(7, 1, at("18:10"), 2100, 9.9, 44.0, 70.2);

        List<Anomaly> events = AnomalyDetector.groupIntoEvents(List.of(spike));

        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.getType()).isEqualTo(Anomaly.Type.PITCH_SPIKE);
            assertThat(event.getSeverity()).isEqualTo(Anomaly.Severity.WARNING);
        });
    }
}
