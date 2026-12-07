package com.neademo.web.anomaly;

import java.util.List;
import java.util.Map;

import com.neademo.web.api.ApiClient;
import com.neademo.web.shell.TimeRange;

import org.springframework.stereotype.Component;

/** The API's anomaly endpoints. Both methods throw ApiException, as ApiClient.get does. */
@Component
public class AnomalyApi {

    private final ApiClient api;

    public AnomalyApi(ApiClient api) {
        this.api = api;
    }

    /**
     * GET /anomalies: events that started in the range, newest first.
     *
     * @param cursor the previous page's {@code nextCursor}, or null for the first page
     */
    public AnomalyPage page(TimeRange range, AnomalyFilters filters, String cursor, int limit) {
        Map<String, Object> params = range.apiParams();
        params.putAll(filters.asMap());
        params.put("cursor", cursor);
        params.put("limit", limit);
        return api.get("/anomalies", params, AnomalyPage.class);
    }

    /** GET /anomalies/summary: counts for the range. The API filters these by farm and turbine only. */
    public AnomalySummary summary(TimeRange range, AnomalyFilters filters) {
        Map<String, Object> params = range.apiParams();
        params.put("farm", filters.farm());
        params.put("turbine", filters.turbine());
        return api.get("/anomalies/summary", params, AnomalySummary.class);
    }

    /** One page of events; {@code nextCursor} is null on the last page. */
    public record AnomalyPage(List<Anomaly> items, String nextCursor) {
    }

    public record AnomalySummary(int total, Map<String, Integer> bySeverity, Map<String, Integer> byType) {

        public int severity(String severity) {
            return bySeverity == null ? 0 : bySeverity.getOrDefault(severity, 0);
        }

        public int type(String type) {
            return byType == null ? 0 : byType.getOrDefault(type, 0);
        }
    }
}
