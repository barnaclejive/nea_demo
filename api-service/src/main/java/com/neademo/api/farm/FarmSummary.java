package com.neademo.api.farm;

import java.math.BigDecimal;

import com.neademo.api.common.Status;
import com.neademo.api.fleet.Period;

/**
 * One farm for the comparison table and map. {@code ratedPowerKw} is the sum of
 * its turbines' rated power; {@code status} describes the last hour of data, not
 * the selected range.
 */
public record FarmSummary(String code, String name, BigDecimal latitude, BigDecimal longitude,
                          int turbineCount, long reportingTurbines, BigDecimal ratedPowerKw, Status status,
                          Period current, Double previousCapacityFactor) {
}
