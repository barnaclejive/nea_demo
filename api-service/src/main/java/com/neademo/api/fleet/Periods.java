package com.neademo.api.fleet;

import com.neademo.api.common.Resolution;
import com.neademo.api.common.TimeRange;

/**
 * Figures for a range and for the range of equal length just before it.
 * {@code range} is the range actually covered: the request widened to whole buckets.
 */
public record Periods(TimeRange range, Resolution resolution, Period current, Period previous) {
}
