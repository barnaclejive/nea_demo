package com.neademo.api.common;

import java.time.Duration;
import java.time.Instant;

/** A time range from the request: {@code from} is inclusive, {@code to} is exclusive, both UTC. */
public record TimeRange(Instant from, Instant to) {

    /** Validates the range a caller asked for. */
    public static TimeRange of(Instant from, Instant to) {
        if (!to.isAfter(from)) {
            throw new BadRequestException("'to' must be after 'from'");
        }
        return new TimeRange(from, to);
    }

    public Duration length() {
        return Duration.between(from, to);
    }

    /** The range of equal length immediately before this one. */
    public TimeRange previous() {
        return new TimeRange(from.minus(length()), from);
    }

    public boolean contains(Instant time) {
        return !time.isBefore(from) && time.isBefore(to);
    }
}
