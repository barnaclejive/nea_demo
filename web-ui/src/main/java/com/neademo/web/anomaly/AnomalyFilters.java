package com.neademo.web.anomaly;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.util.UriUtils;

/**
 * The anomaly filters chosen in the URL. Each is null when not set. They go to the API
 * unchanged, and into every link that must keep them (paging, CSV export).
 */
public record AnomalyFilters(String farm, String turbine, String type, String severity) {

    /** Reads the request parameters: blank means "not set"; codes are upper case in the API. */
    public static AnomalyFilters of(String farm, String turbine, String type, String severity) {
        return new AnomalyFilters(clean(farm), clean(turbine), clean(type), clean(severity));
    }

    public static AnomalyFilters forTurbine(String turbineCode) {
        return new AnomalyFilters(null, turbineCode, null, null);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }

    /** The filters as API parameters; unset ones have a null value, which ApiClient leaves out. */
    public Map<String, String> asMap() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("farm", farm);
        params.put("turbine", turbine);
        params.put("type", type);
        params.put("severity", severity);
        return params;
    }

    /** For appending to a link after the time range: "&farm=FARM01&type=PITCH_SPIKE", or "" if none is set. */
    public String query() {
        StringBuilder query = new StringBuilder();
        asMap().forEach((name, value) -> {
            if (value != null) {
                query.append('&').append(name).append('=').append(UriUtils.encode(value, StandardCharsets.UTF_8));
            }
        });
        return query.toString();
    }
}
