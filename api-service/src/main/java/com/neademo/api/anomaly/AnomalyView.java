package com.neademo.api.anomaly;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import com.neademo.api.dataload.AnomalyDetector;
import com.neademo.api.model.Anomaly;
import com.neademo.api.model.Turbine;

/** An anomaly event as the API returns it: codes and names instead of ids, plus a readable description. */
public record AnomalyView(long id, String turbineCode, String farmCode, String farmName,
                          Anomaly.Type type, Anomaly.Severity severity,
                          Instant startedAt, Instant endedAt, long durationMinutes, int readingCount,
                          BigDecimal peakValue, String peakUnit, BigDecimal contextValue, String description) {

    private static final int READING_MINUTES = 5;

    /** @param turbine the anomaly's turbine, with its farm loaded */
    public static AnomalyView of(Anomaly anomaly, Turbine turbine) {
        // endedAt is the last anomalous reading, which itself covers five minutes.
        long minutes = Duration.between(anomaly.getStartedAt(), anomaly.getEndedAt()).toMinutes() + READING_MINUTES;
        return new AnomalyView(anomaly.getId(), turbine.getCode(), turbine.getFarm().getCode(),
                turbine.getFarm().getName(), anomaly.getType(), anomaly.getSeverity(),
                anomaly.getStartedAt(), anomaly.getEndedAt(), minutes, anomaly.getReadingCount(),
                anomaly.getPeakValue(), unit(anomaly.getType()), anomaly.getContextValue(), describe(anomaly));
    }

    private static String unit(Anomaly.Type type) {
        return switch (type) {
            case GEARBOX_OVERHEAT -> "°C";
            case PITCH_SPIKE -> "°";
            case ZERO_OUTPUT_IN_WIND -> "kW";
        };
    }

    /** The limits quoted are the detector's own thresholds. */
    private static String describe(Anomaly anomaly) {
        return switch (anomaly.getType()) {
            case GEARBOX_OVERHEAT -> "Gearbox at %s °C (limit %.0f °C)"
                    .formatted(anomaly.getPeakValue(), AnomalyDetector.GEARBOX_OVERHEAT_C);
            case PITCH_SPIKE -> "Blade pitch at %s° (limit %.0f°)"
                    .formatted(anomaly.getPeakValue(), AnomalyDetector.PITCH_SPIKE_DEG);
            case ZERO_OUTPUT_IN_WIND -> "No output in %s m/s wind (output expected from %.0f m/s)"
                    .formatted(anomaly.getContextValue(), AnomalyDetector.ZERO_OUTPUT_MIN_WIND_MS);
        };
    }
}
