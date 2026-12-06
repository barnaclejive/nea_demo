package com.neademo.api.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

/** The values one telemetry reading carries. Shared by {@link Reading} and {@link TurbineLatest}. */
@MappedSuperclass
public abstract class Measurements {

    /** When the reading arrived, as opposed to when it was measured. */
    @Column(name = "received_at", nullable = false)
    protected Instant receivedAt;

    @Column(name = "power_kw", nullable = false, precision = 7, scale = 1)
    protected BigDecimal powerKw;

    @Column(name = "wind_ms", nullable = false, precision = 4, scale = 1)
    protected BigDecimal windMs;

    @Column(name = "rotor_rpm", nullable = false, precision = 4, scale = 1)
    protected BigDecimal rotorRpm;

    @Column(name = "pitch_deg", nullable = false, precision = 4, scale = 1)
    protected BigDecimal pitchDeg;

    @Column(name = "gearbox_temp_c", nullable = false, precision = 5, scale = 1)
    protected BigDecimal gearboxTempC;

    public Instant getReceivedAt() { return receivedAt; }
    public BigDecimal getPowerKw() { return powerKw; }
    public BigDecimal getWindMs() { return windMs; }
    public BigDecimal getRotorRpm() { return rotorRpm; }
    public BigDecimal getPitchDeg() { return pitchDeg; }
    public BigDecimal getGearboxTempC() { return gearboxTempC; }
}
