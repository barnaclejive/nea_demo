package com.neademo.web.fleet;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.neademo.web.api.ApiClient;
import com.neademo.web.api.ApiException;
import com.neademo.web.shell.TimeRange;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/**
 * The API calls behind the overview and farm pages, one method per endpoint, and the
 * records their JSON is read into (see docs/api_contract.md). Every method throws
 * {@link ApiException} when the API is down or answers with an error.
 *
 * In the records, a boxed type (Double, Integer) marks a figure the API may send as null,
 * meaning "no data"; pages show those as a dash.
 */
@Component
public class FleetApi {

    private final ApiClient api;

    public FleetApi(ApiClient api) {
        this.api = api;
    }

    /** GET /fleet/summary: fleet figures for the range and for the range of equal length before it. */
    public FleetSummary summary(TimeRange range) {
        return required(api.get("/fleet/summary", range.apiParams(), FleetSummary.class));
    }

    /** GET /farms: every farm with its figures for the range, sorted by code. */
    public List<Farm> farms(TimeRange range) {
        return required(api.get("/farms", range.apiParams(), new ParameterizedTypeReference<List<Farm>>() { }));
    }

    /** GET /farms/{code}: one farm. An unknown code is an ApiException with notFound(). */
    public Farm farm(String code, TimeRange range) {
        return required(api.get("/farms/" + code, range.apiParams(), Farm.class));
    }

    /** GET /farms/{code}/turbines: one page of the farm's turbines, sorted by code. */
    public TurbinePage turbines(String farmCode, TimeRange range, int page, int size) {
        Map<String, Object> params = range.apiParams();
        params.put("page", page);
        params.put("size", size);
        return required(api.get("/farms/" + farmCode + "/turbines", params, TurbinePage.class));
    }

    /** GET /anomalies: the newest events that started in the range. */
    public List<Anomaly> recentAnomalies(TimeRange range, int limit) {
        Map<String, Object> params = range.apiParams();
        params.put("limit", limit);
        return required(api.get("/anomalies", params, AnomalyPage.class)).items();
    }

    /** An empty answer is as useless to a page as no answer, so it is reported the same way. */
    private static <T> T required(T body) {
        if (body == null) {
            throw new ApiException(0, "The API sent an empty answer", null);
        }
        return body;
    }

    // ---- The API's JSON, as records. Only the fields the pages use. ----

    /** Figures for one time range. Ratios are 0 to 1. */
    public record Period(Double energyMwh, Double expectedEnergyMwh, Double capacityFactor, Double completeness,
                         Double lateShare, Double avgWindMs, Integer anomalyCount, Integer criticalCount) {

        static final Period NO_DATA = new Period(null, null, null, null, null, null, null, null);

        /** Anomalies that are not critical, or null when the counts are missing. */
        public Integer warningCount() {
            return anomalyCount == null || criticalCount == null ? null : anomalyCount - criticalCount;
        }
    }

    public record FleetSummary(String resolution, Period current, Period previous) {

        public FleetSummary {
            current = current != null ? current : Period.NO_DATA;
            previous = previous != null ? previous : Period.NO_DATA;
        }
    }

    /** A farm with its figures for the range. Status describes the last hour of data, not the range. */
    public record Farm(String code, String name, Double latitude, Double longitude, int turbineCount,
                       int reportingTurbines, Double ratedPowerKw, String status, Period current,
                       Double previousCapacityFactor) {

        public Farm {
            current = current != null ? current : Period.NO_DATA;
        }

        public int notReportingTurbines() {
            return turbineCount - reportingTurbines;
        }
    }

    /** A turbine's most recent reading. */
    public record Latest(Instant ts, Double powerKw, Double windMs, Double rotorRpm, Double pitchDeg,
                         Double gearboxTempC) {
    }

    /** A row of a farm's turbine table. {@code latest} is null for a turbine with no readings at all. */
    public record Turbine(String code, Double ratedPowerKw, String status, Latest latest, Double capacityFactor,
                          Double completeness, Integer anomalyCount) {
    }

    public record TurbinePage(List<Turbine> items, int page, int size, int total) {

        public TurbinePage {
            items = items != null ? items : List.of();
        }
    }

    public record Anomaly(long id, String turbineCode, String farmCode, String farmName, String type,
                          String severity, Instant startedAt, Integer durationMinutes, String description) {

        /** The type in words: "Gearbox overheating" for GEARBOX_OVERHEAT. */
        public String typeLabel() {
            return com.neademo.web.anomaly.AnomalyType.labelOf(type);
        }
    }

    record AnomalyPage(List<Anomaly> items) {

        AnomalyPage {
            items = items != null ? items : List.of();
        }
    }
}
