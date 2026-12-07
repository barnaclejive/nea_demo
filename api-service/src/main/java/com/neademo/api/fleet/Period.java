package com.neademo.api.fleet;

/**
 * Figures for one time range. Ratios are 0 to 1. A figure with no readings
 * behind it is null, never 0, so "no data" cannot be mistaken for "no output".
 */
public record Period(Double energyMwh, Double expectedEnergyMwh, Double capacityFactor, Double completeness,
                     Double lateShare, Double avgWindMs, long anomalyCount, long criticalCount) {
}
