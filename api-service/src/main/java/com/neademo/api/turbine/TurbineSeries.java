package com.neademo.api.turbine;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.neademo.api.anomaly.AnomalyView;
import com.neademo.api.common.Resolution;

/**
 * One turbine's chart data: the points, where data is missing, and the anomaly
 * events to shade. {@code resolution} says which table the points came from.
 */
public record TurbineSeries(Resolution resolution, long bucketSeconds, List<Point> points, List<Gap> gaps,
                            List<AnomalyView> anomalies) {

    /**
     * For RAW a point is one reading and the Max values equal the plain values. For
     * rollups the plain values are bucket averages and the Max values are bucket
     * maximums, so a short spike stays visible when zoomed out.
     */
    public record Point(Instant t, Double powerKw, Double expectedPowerKw, Double windMs, Double rotorRpm,
                        Double pitchDeg, Double pitchMaxDeg, Double gearboxTempC, Double gearboxTempMaxC,
                        long readingCount, long expectedCount) {
    }

    /** A stretch with no data: {@code from} inclusive, {@code to} exclusive. */
    public record Gap(Instant from, Instant to) {
    }

    /**
     * Walks the buckets from {@code from} up to {@code to} and returns each run of
     * consecutive buckets that are not in {@code present}.
     */
    static List<Gap> findGaps(Set<Instant> present, Instant from, Instant to, long bucketSeconds) {
        List<Gap> gaps = new ArrayList<>();
        Instant gapStart = null;
        Instant bucket = from;
        for (; bucket.isBefore(to); bucket = bucket.plusSeconds(bucketSeconds)) {
            boolean missing = !present.contains(bucket);
            if (missing && gapStart == null) {
                gapStart = bucket;
            } else if (!missing && gapStart != null) {
                gaps.add(new Gap(gapStart, bucket));
                gapStart = null;
            }
        }
        if (gapStart != null) {
            gaps.add(new Gap(gapStart, bucket));   // still missing at the end: the gap runs to the end of the last bucket
        }
        return gaps;
    }
}
