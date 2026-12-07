package com.neademo.api.fleet;

import java.time.Instant;

import com.neademo.api.common.Resolution;

/** Fleet figures for a range and the one before it. {@code from} and {@code to} are the range actually covered. */
public record FleetSummary(Instant from, Instant to, Resolution resolution, Period current, Period previous) {
}
