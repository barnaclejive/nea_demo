package com.neademo.api.anomaly;

import java.util.List;

/** One page of events. {@code nextCursor} is null on the last page. */
public record AnomalyPage(List<AnomalyView> items, String nextCursor) {
}
