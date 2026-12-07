package com.neademo.web.api;

import java.time.Instant;

/**
 * The API's answer to GET /api/v1/fleet/status, plus whether the API answered at all.
 * The filter bar shows it on every page, and {@code dataThrough} is the "now" that
 * time-range presets end at.
 */
public record FleetStatus(boolean available, Instant dataThrough, Instant dataFrom, int farmCount,
                          int turbineCount, int reportingTurbines, Thresholds thresholds) {

    /** The anomaly detection limits, so pages show the real ones. */
    public record Thresholds(double gearboxTempC, double pitchDeg, double zeroOutputMinWindMs) {
    }

    public static FleetStatus unavailable() {
        return new FleetStatus(false, null, null, 0, 0, 0, null);
    }

    /** False when the API is down or the database holds no readings yet. */
    public boolean hasData() {
        return available && dataThrough != null;
    }
}
