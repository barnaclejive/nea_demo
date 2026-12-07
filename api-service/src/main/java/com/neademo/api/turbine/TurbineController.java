package com.neademo.api.turbine;

import java.io.IOException;
import java.time.Instant;

import jakarta.servlet.http.HttpServletResponse;

import com.neademo.api.common.Params;
import com.neademo.api.common.TimeRange;
import com.neademo.api.model.Turbine;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** One turbine's drill-down. Turbines are identified by code (TURB014). */
@RestController
@RequestMapping("/api/v1/turbines/{code}")
public class TurbineController {

    private final TurbineService service;

    public TurbineController(TurbineService service) {
        this.service = service;
    }

    @GetMapping
    public TurbineDetail detail(@PathVariable String code) {
        return service.detail(code);
    }

    @GetMapping("/series")
    public TurbineSeries series(@PathVariable String code, @RequestParam Instant from, @RequestParam Instant to,
                                @RequestParam(defaultValue = "600") int maxPoints) {
        return service.series(code, TimeRange.of(from, to), Params.maxPoints(maxPoints));
    }

    @GetMapping("/readings")
    public ReadingPage readings(@PathVariable String code, @RequestParam Instant from, @RequestParam Instant to,
                                @RequestParam(required = false) Instant before,
                                @RequestParam(defaultValue = "100") int limit) {
        return service.readings(code, TimeRange.of(from, to), before, Params.pageSize("limit", limit));
    }

    /** Written straight to the response as it is read, so the export is never held in memory. */
    @GetMapping("/readings.csv")
    public void readingsCsv(@PathVariable String code, @RequestParam Instant from, @RequestParam Instant to,
                            HttpServletResponse response) throws IOException {
        Turbine turbine = service.find(code);   // an unknown code fails here, before any output
        TimeRange range = TimeRange.of(from, to);
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + turbine.getCode() + "-readings.csv\"");
        service.writeReadingsCsv(turbine, range, response.getWriter());
    }
}
