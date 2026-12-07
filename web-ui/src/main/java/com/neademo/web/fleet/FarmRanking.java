package com.neademo.web.fleet;

import java.util.Comparator;
import java.util.List;

import com.neademo.web.fleet.FleetApi.Farm;

/**
 * The overview's capacity-factor ranking: farms from best to worst, each with its bar and
 * previous-period marker as a percentage of the bar's width. Capacity factor is output
 * divided by rated power, so farms with different turbines compare fairly.
 */
public final class FarmRanking {

    /** One row. The percentages are null when the farm has no data for that period. */
    public record Row(Farm farm, Double barPercent, Double previousPercent) {
    }

    private FarmRanking() {
    }

    /** Farms without a capacity factor go last. */
    public static List<Row> of(List<Farm> farms) {
        return farms.stream()
                .sorted(Comparator.comparing((Farm f) -> f.current().capacityFactor(),
                        Comparator.nullsFirst(Comparator.naturalOrder())).reversed())
                .map(f -> new Row(f, percent(f.current().capacityFactor()), percent(f.previousCapacityFactor())))
                .toList();
    }

    /** A 0-to-1 ratio as 0 to 100, kept inside the bar. */
    private static Double percent(Double ratio) {
        return ratio == null ? null : Math.max(0, Math.min(100, ratio * 100));
    }
}
