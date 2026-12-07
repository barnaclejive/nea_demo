package com.neademo.api.farm;

import java.math.BigDecimal;
import java.util.List;

import com.neademo.api.common.LatestReading;
import com.neademo.api.common.Status;

/** One page of a farm's turbines, sorted by code. {@code total} is the farm's turbine count. */
public record TurbinePage(List<Row> items, int page, int size, int total) {

    /** Capacity factor, completeness and anomaly count are for the selected range; status and latest are "now". */
    public record Row(String code, BigDecimal ratedPowerKw, Status status, LatestReading latest,
                      Double capacityFactor, Double completeness, long anomalyCount) {
    }
}
