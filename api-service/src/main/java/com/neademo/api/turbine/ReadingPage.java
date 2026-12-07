package com.neademo.api.turbine;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.neademo.api.model.Anomaly;

/**
 * A page of raw readings, newest first. Pass {@code nextCursor} back as
 * {@code before} for the next page; it is null on the last page.
 */
public record ReadingPage(List<Row> items, String nextCursor) {

    /**
     * {@code late} means received 7 or more minutes after it was measured.
     * {@code anomalyTypes} lists the events the reading falls inside.
     */
    public record Row(Instant ts, Instant receivedAt, long delayMinutes, boolean late,
                      BigDecimal powerKw, Double expectedPowerKw, BigDecimal windMs, BigDecimal rotorRpm,
                      BigDecimal pitchDeg, BigDecimal gearboxTempC, List<Anomaly.Type> anomalyTypes) {
    }
}
