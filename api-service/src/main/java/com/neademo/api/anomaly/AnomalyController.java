package com.neademo.api.anomaly;

import java.io.IOException;
import java.time.Instant;

import jakarta.servlet.http.HttpServletResponse;

import com.neademo.api.common.Params;
import com.neademo.api.common.TimeRange;
import com.neademo.api.model.Anomaly;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Detected anomaly events across the fleet. */
@RestController
@RequestMapping("/api/v1")
public class AnomalyController {

    private final AnomalyService service;

    public AnomalyController(AnomalyService service) {
        this.service = service;
    }

    @GetMapping("/anomalies")
    public AnomalyPage list(@RequestParam Instant from, @RequestParam Instant to,
                            @RequestParam(required = false) String farm,
                            @RequestParam(required = false) String turbine,
                            @RequestParam(required = false) Anomaly.Type type,
                            @RequestParam(required = false) Anomaly.Severity severity,
                            @RequestParam(required = false) String cursor,
                            @RequestParam(defaultValue = "50") int limit) {
        Params.pageSize("limit", limit);
        AnomalyFilter filter = service.filter(TimeRange.of(from, to), farm, turbine, type, severity);
        return service.page(filter, cursor == null ? null : AnomalyCursor.parse(cursor), limit);
    }

    @GetMapping("/anomalies/summary")
    public AnomalySummary summary(@RequestParam Instant from, @RequestParam Instant to,
                                  @RequestParam(required = false) String farm,
                                  @RequestParam(required = false) String turbine) {
        return service.summary(service.filter(TimeRange.of(from, to), farm, turbine, null, null));
    }

    /** Written straight to the response as it is read, so the export is never held in memory. */
    @GetMapping("/anomalies.csv")
    public void csv(@RequestParam Instant from, @RequestParam Instant to,
                    @RequestParam(required = false) String farm,
                    @RequestParam(required = false) String turbine,
                    @RequestParam(required = false) Anomaly.Type type,
                    @RequestParam(required = false) Anomaly.Severity severity,
                    HttpServletResponse response) throws IOException {
        AnomalyFilter filter = service.filter(TimeRange.of(from, to), farm, turbine, type, severity);
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"anomalies.csv\"");
        service.writeCsv(filter, response.getWriter());
    }
}
