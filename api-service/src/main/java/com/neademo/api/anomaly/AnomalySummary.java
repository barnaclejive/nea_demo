package com.neademo.api.anomaly;

import java.util.Map;

import com.neademo.api.model.Anomaly;

/** Event counts for a filter. Every severity and type is present, with 0 when there are none. */
public record AnomalySummary(long total, Map<Anomaly.Severity, Long> bySeverity, Map<Anomaly.Type, Long> byType) {
}
