package com.neademo.api.anomaly;

import com.neademo.api.common.TimeRange;
import com.neademo.api.model.Anomaly;

/** Which events to return: those that started in the range, optionally narrowed. Null means "any". */
public record AnomalyFilter(TimeRange range, Integer farmId, Integer turbineId,
                            Anomaly.Type type, Anomaly.Severity severity) {

    public static AnomalyFilter inRange(TimeRange range) {
        return new AnomalyFilter(range, null, null, null, null);
    }
}
