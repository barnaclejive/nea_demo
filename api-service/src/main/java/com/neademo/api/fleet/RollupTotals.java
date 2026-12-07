package com.neademo.api.fleet;

import com.neademo.api.anomaly.AnomalyCounts;
import com.neademo.api.common.Numbers;
import com.neademo.api.model.FarmRollup;

/**
 * Adds up farm rollup rows. The rollups store sums and counts, not averages, so
 * any set of rows (several hours, several farms) combines correctly and the
 * ratios are worked out once at the end.
 */
public final class RollupTotals {

    private long readings;
    private long late;
    private long expected;
    private double powerSumKw;
    private double expectedPowerSumKw;
    private double ratedPowerSumKw;
    private double windSumMs;

    /**
     * @param dueSlots readings one turbine owes in this row's bucket (12 for a full
     *                 hour; fewer for the hour the data ends in)
     */
    public void add(FarmRollup row, long dueSlots) {
        readings += row.getReadingCount();
        late += row.getLateCount();
        expected += row.getTurbineCount() * dueSlots;
        powerSumKw += row.getPowerSumKw().doubleValue();
        expectedPowerSumKw += row.getExpectedPowerSumKw().doubleValue();
        ratedPowerSumKw += row.getRatedPowerSumKw().doubleValue();
        windSumMs += row.getWindSumMs().doubleValue();
    }

    public void add(RollupTotals other) {
        readings += other.readings;
        late += other.late;
        expected += other.expected;
        powerSumKw += other.powerSumKw;
        expectedPowerSumKw += other.expectedPowerSumKw;
        ratedPowerSumKw += other.ratedPowerSumKw;
        windSumMs += other.windSumMs;
    }

    public Period toPeriod(AnomalyCounts anomalies) {
        return new Period(Numbers.energyMwh(powerSumKw, readings), Numbers.energyMwh(expectedPowerSumKw, readings),
                capacityFactor(), completeness(), Numbers.ratio(late, readings), avgWindMs(),
                anomalies.total(), anomalies.critical());
    }

    /** Output as a share of what the turbines that reported could have produced at rated power. */
    public Double capacityFactor() {
        return Numbers.ratio(powerSumKw, ratedPowerSumKw);
    }

    public Double completeness() {
        return Numbers.ratio(readings, expected);
    }

    public Double avgWindMs() {
        return Numbers.average(windSumMs, readings);
    }

    /** Combined output averaged over a number of 5-minute slots. */
    public Double avgPowerKw(long slots) {
        return Numbers.average(powerSumKw, slots);
    }

    public Double avgExpectedPowerKw(long slots) {
        return Numbers.average(expectedPowerSumKw, slots);
    }
}
