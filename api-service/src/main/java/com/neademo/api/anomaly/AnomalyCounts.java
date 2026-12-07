package com.neademo.api.anomaly;

/** How many events, and how many of them critical. */
public record AnomalyCounts(long total, long critical) {

    public static final AnomalyCounts NONE = new AnomalyCounts(0, 0);

    public AnomalyCounts plus(AnomalyCounts other) {
        return new AnomalyCounts(total + other.total, critical + other.critical);
    }
}
