package com.neademo.api.fleet;

import java.time.Instant;

import com.neademo.api.dataload.AnomalyDetector;

/**
 * How much data is loaded and how current it is. {@code dataThrough} is what the
 * website treats as "now". The thresholds are the anomaly detector's, so charts
 * can draw the same limit lines the detector used.
 */
public record FleetStatus(Instant dataThrough, Instant dataFrom, int farmCount, int turbineCount,
                          long reportingTurbines, Thresholds thresholds) {

    public record Thresholds(double gearboxTempC, double pitchDeg, double zeroOutputMinWindMs) {

        public static final Thresholds CURRENT = new Thresholds(AnomalyDetector.GEARBOX_OVERHEAT_C,
                AnomalyDetector.PITCH_SPIKE_DEG, AnomalyDetector.ZERO_OUTPUT_MIN_WIND_MS);
    }
}
