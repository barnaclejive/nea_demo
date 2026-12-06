package com.neademo.api.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.MappedSuperclass;

/**
 * A pre-aggregated summary of one turbine's readings over an hour or a day.
 * Charts over long ranges read these instead of raw readings.
 *
 * Sums and counts are stored, not averages, so buckets can be combined correctly:
 * average power = powerSumKw / readingCount; capacity factor = powerSumKw /
 * ratedPowerSumKw; completeness = readingCount / expectedCount. A bucket is
 * recalculated from the raw readings whenever data for it arrives, which is what
 * makes late or repeated data safe.
 */
@MappedSuperclass
public abstract class TurbineRollup {

    @EmbeddedId
    protected TurbineBucketId id;

    /** Readings a complete bucket should have: 12 per hour, 288 per day. */
    @Column(name = "expected_count", nullable = false)
    protected int expectedCount;

    @Column(name = "reading_count", nullable = false)
    protected int readingCount;

    /** Readings received 7 or more minutes after they were measured. */
    @Column(name = "late_count", nullable = false)
    protected int lateCount;

    @Column(name = "power_sum_kw", nullable = false, precision = 12, scale = 1)
    protected BigDecimal powerSumKw;

    /** What the power curve predicts for the measured wind, summed over the readings. */
    @Column(name = "expected_power_sum_kw", nullable = false, precision = 12, scale = 1)
    protected BigDecimal expectedPowerSumKw;

    @Column(name = "rated_power_sum_kw", nullable = false, precision = 12, scale = 1)
    protected BigDecimal ratedPowerSumKw;

    @Column(name = "wind_sum_ms", nullable = false, precision = 10, scale = 1)
    protected BigDecimal windSumMs;

    @Column(name = "rotor_sum_rpm", nullable = false, precision = 10, scale = 1)
    protected BigDecimal rotorSumRpm;

    @Column(name = "pitch_sum_deg", nullable = false, precision = 10, scale = 1)
    protected BigDecimal pitchSumDeg;

    @Column(name = "pitch_max_deg", nullable = false, precision = 4, scale = 1)
    protected BigDecimal pitchMaxDeg;

    @Column(name = "gearbox_temp_sum_c", nullable = false, precision = 10, scale = 1)
    protected BigDecimal gearboxTempSumC;

    @Column(name = "gearbox_temp_max_c", nullable = false, precision = 5, scale = 1)
    protected BigDecimal gearboxTempMaxC;

    public TurbineBucketId getId() { return id; }
    public int getExpectedCount() { return expectedCount; }
    public int getReadingCount() { return readingCount; }
    public int getLateCount() { return lateCount; }
    public BigDecimal getPowerSumKw() { return powerSumKw; }
    public BigDecimal getExpectedPowerSumKw() { return expectedPowerSumKw; }
    public BigDecimal getRatedPowerSumKw() { return ratedPowerSumKw; }
    public BigDecimal getWindSumMs() { return windSumMs; }
    public BigDecimal getRotorSumRpm() { return rotorSumRpm; }
    public BigDecimal getPitchSumDeg() { return pitchSumDeg; }
    public BigDecimal getPitchMaxDeg() { return pitchMaxDeg; }
    public BigDecimal getGearboxTempSumC() { return gearboxTempSumC; }
    public BigDecimal getGearboxTempMaxC() { return gearboxTempMaxC; }
}
