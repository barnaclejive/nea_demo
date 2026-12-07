package com.neademo.api.anomaly;

import java.time.Instant;

import com.neademo.api.common.BadRequestException;
import com.neademo.api.model.Anomaly;

/**
 * Where a page of anomalies ended: the start time and id of its last event.
 * The list is sorted by start time then id, both descending, so the next page is
 * "everything after this pair". Unlike a page number this stays fast however deep
 * the caller pages, and is not thrown off by new events arriving.
 *
 * Sent to the caller as text ({@code <epoch millis>_<id>}) that it passes back unchanged.
 */
public record AnomalyCursor(Instant startedAt, long id) {

    public static AnomalyCursor after(Anomaly last) {
        return new AnomalyCursor(last.getStartedAt(), last.getId());
    }

    public static AnomalyCursor parse(String text) {
        try {
            String[] parts = text.split("_");
            return new AnomalyCursor(Instant.ofEpochMilli(Long.parseLong(parts[0])), Long.parseLong(parts[1]));
        } catch (RuntimeException e) {
            throw new BadRequestException("Parameter 'cursor' is not a cursor returned by this API");
        }
    }

    public String text() {
        return startedAt.toEpochMilli() + "_" + id;
    }
}
