package com.neademo.api.farm;

import java.time.Instant;
import java.util.List;

import com.neademo.api.common.Params;
import com.neademo.api.common.TimeRange;
import com.neademo.api.fleet.Series;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Farm comparison and one farm's detail. Farms are identified by code (FARM01). */
@RestController
@RequestMapping("/api/v1/farms")
public class FarmController {

    private final FarmService service;

    public FarmController(FarmService service) {
        this.service = service;
    }

    @GetMapping
    public List<FarmSummary> farms(@RequestParam Instant from, @RequestParam Instant to) {
        return service.farms(TimeRange.of(from, to));
    }

    @GetMapping("/{code}")
    public FarmSummary farm(@PathVariable String code, @RequestParam Instant from, @RequestParam Instant to) {
        return service.farm(code, TimeRange.of(from, to));
    }

    @GetMapping("/{code}/series")
    public Series series(@PathVariable String code, @RequestParam Instant from, @RequestParam Instant to,
                         @RequestParam(defaultValue = "300") int maxPoints) {
        return service.series(code, TimeRange.of(from, to), Params.maxPoints(maxPoints));
    }

    @GetMapping("/{code}/turbines")
    public TurbinePage turbines(@PathVariable String code, @RequestParam Instant from, @RequestParam Instant to,
                                @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "50") int size) {
        Params.between("page", page, 0, Integer.MAX_VALUE);
        return service.turbines(code, TimeRange.of(from, to), page, Params.pageSize("size", size));
    }
}
