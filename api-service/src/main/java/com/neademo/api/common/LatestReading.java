package com.neademo.api.common;

import java.math.BigDecimal;
import java.time.Instant;

import com.neademo.api.model.TurbineLatest;

/** A turbine's most recent reading. */
public record LatestReading(Instant ts, Instant receivedAt, BigDecimal powerKw, BigDecimal windMs,
                            BigDecimal rotorRpm, BigDecimal pitchDeg, BigDecimal gearboxTempC) {

    /** Null when the turbine has never reported. */
    public static LatestReading of(TurbineLatest latest) {
        if (latest == null) {
            return null;
        }
        return new LatestReading(latest.getTs(), latest.getReceivedAt(), latest.getPowerKw(), latest.getWindMs(),
                latest.getRotorRpm(), latest.getPitchDeg(), latest.getGearboxTempC());
    }
}
