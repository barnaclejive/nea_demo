package com.neademo.api.common;

import java.time.Duration;
import java.time.Instant;

/**
 * The size of the time buckets an answer is built from, which is also which
 * table it is read from: raw 5-minute readings, hourly rollups or daily rollups.
 */
public enum Resolution {

    RAW(300), HOURLY(3600), DAILY(86400);

    /** Farm and fleet figures use hourly rollups up to this range length, daily beyond it. */
    public static final Duration HOURLY_UP_TO = Duration.ofDays(14);

    private final long seconds;

    Resolution(long seconds) {
        this.seconds = seconds;
    }

    public long seconds() {
        return seconds;
    }

    /** Farm and fleet figures: hourly rollups for short ranges, daily for long ones. */
    public static Resolution forFarms(TimeRange range) {
        return range.length().compareTo(HOURLY_UP_TO) <= 0 ? HOURLY : DAILY;
    }

    /** One turbine's chart: the finest resolution that gives at most {@code maxPoints} points. */
    public static Resolution forTurbine(TimeRange range, int maxPoints) {
        for (Resolution resolution : values()) {
            if (resolution.bucketsIn(resolution.widen(range)) <= maxPoints) {
                return resolution;
            }
        }
        return DAILY;
    }

    /** The start of the bucket that contains the time. Buckets are aligned to UTC. */
    public Instant floor(Instant time) {
        long epoch = time.getEpochSecond();
        return Instant.ofEpochSecond(epoch - Math.floorMod(epoch, seconds));
    }

    /** The time itself if it is a bucket start, otherwise the start of the next bucket. */
    public Instant ceil(Instant time) {
        Instant floor = floor(time);
        return floor.equals(time) ? time : floor.plusSeconds(seconds);
    }

    /** Widens a range to whole buckets. */
    public TimeRange widen(TimeRange range) {
        return new TimeRange(floor(range.from()), ceil(range.to()));
    }

    /** Number of buckets in a range that is already aligned to whole buckets. */
    public long bucketsIn(TimeRange aligned) {
        return aligned.length().getSeconds() / seconds;
    }
}
