package com.neademo.api.fleet;

import java.time.Instant;
import java.util.List;

import com.neademo.api.common.Resolution;

/**
 * A trend for the fleet or one farm. {@code bucketSeconds} is the width of each
 * point; it is a multiple of the resolution's bucket when buckets were merged.
 */
public record Series(Resolution resolution, long bucketSeconds, List<Point> points) {

    /** {@code t} is the start of the bucket. Power figures are the combined output of all turbines. */
    public record Point(Instant t, Double avgPowerKw, Double expectedPowerKw, Double capacityFactor,
                        Double completeness, Double avgWindMs) {
    }
}
