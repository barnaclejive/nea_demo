package com.neademo.web.turbine;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.neademo.web.api.ApiClient;
import com.neademo.web.shell.TimeRange;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/**
 * The API calls behind the server-rendered parts of the turbine page. (The charts and
 * "Load older" fetch from the browser through /ui/data.) All methods throw ApiException.
 */
@Component
public class TurbineApi {

    private final ApiClient api;

    public TurbineApi(ApiClient api) {
        this.api = api;
    }

    /** GET /turbines/{code}. An unknown code is an ApiException with notFound(). */
    public Turbine turbine(String code) {
        return api.get("/turbines/" + code, null, Turbine.class);
    }

    /** GET /fleet/tree: every farm with its turbines and their current status. */
    public List<TreeFarm> fleetTree() {
        return api.get("/fleet/tree", null, new ParameterizedTypeReference<List<TreeFarm>>() { });
    }

    /** GET /turbines/{code}/readings: the newest raw readings in the range. */
    public ReadingPage readings(String code, TimeRange range, int limit) {
        Map<String, Object> params = range.apiParams();
        params.put("limit", limit);
        return api.get("/turbines/" + code + "/readings", params, ReadingPage.class);
    }

    public record Turbine(String code, String farmCode, String farmName, Double ratedPowerKw, String status,
                          Latest latest) {
    }

    /** A turbine's most recent reading; the turbine's {@code latest} is null if it has none. */
    public record Latest(Instant ts, Instant receivedAt, Double powerKw, Double windMs, Double rotorRpm,
                         Double pitchDeg, Double gearboxTempC) {
    }

    public record TreeFarm(String code, String name, String status, List<TreeTurbine> turbines) {
    }

    public record TreeTurbine(String code, String status) {
    }

    /** {@code nextCursor} is passed back as {@code before} for the next (older) page; null on the last. */
    public record ReadingPage(List<Reading> items, String nextCursor) {
    }

    /** {@code late}: received 7 or more minutes after it was measured. */
    public record Reading(Instant ts, Instant receivedAt, Integer delayMinutes, boolean late, Double powerKw,
                          Double expectedPowerKw, Double windMs, Double rotorRpm, Double pitchDeg,
                          Double gearboxTempC, List<String> anomalyTypes) {
    }
}
