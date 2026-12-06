package com.neademo.api.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.MappedSuperclass;

/**
 * A pre-aggregated summary of a whole farm over an hour or a day. The fleet
 * overview and farm comparison read these, so their cost depends on the number
 * of farms and time buckets, not on the number of turbines or readings.
 * Same sums-and-counts rules as {@link TurbineRollup}.
 */
@MappedSuperclass
public abstract class FarmRollup {

    @EmbeddedId
    protected FarmBucketId id;

    /** Turbines in the farm. */
    @Column(name = "turbine_count", nullable = false)
    protected int turbineCount;

    /** Turbines with at least one reading in the bucket. */
    @Column(name = "reporting_count", nullable = false)
    protected int reportingCount;

    @Column(name = "expected_count", nullable = false)
    protected int expectedCount;

    @Column(name = "reading_count", nullable = false)
    protected int readingCount;

    @Column(name = "late_count", nullable = false)
    protected int lateCount;

    @Column(name = "power_sum_kw", nullable = false, precision = 14, scale = 1)
    protected BigDecimal powerSumKw;

    @Column(name = "expected_power_sum_kw", nullable = false, precision = 14, scale = 1)
    protected BigDecimal expectedPowerSumKw;

    @Column(name = "rated_power_sum_kw", nullable = false, precision = 14, scale = 1)
    protected BigDecimal ratedPowerSumKw;

    @Column(name = "wind_sum_ms", nullable = false, precision = 12, scale = 1)
    protected BigDecimal windSumMs;

    public FarmBucketId getId() { return id; }
    public int getTurbineCount() { return turbineCount; }
    public int getReportingCount() { return reportingCount; }
    public int getExpectedCount() { return expectedCount; }
    public int getReadingCount() { return readingCount; }
    public int getLateCount() { return lateCount; }
    public BigDecimal getPowerSumKw() { return powerSumKw; }
    public BigDecimal getExpectedPowerSumKw() { return expectedPowerSumKw; }
    public BigDecimal getRatedPowerSumKw() { return ratedPowerSumKw; }
    public BigDecimal getWindSumMs() { return windSumMs; }
}
