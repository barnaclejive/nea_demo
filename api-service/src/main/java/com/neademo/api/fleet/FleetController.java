package com.neademo.api.fleet;

import java.time.Instant;
import java.util.List;

import com.neademo.api.common.FleetState;
import com.neademo.api.common.FleetStateReader;
import com.neademo.api.common.Params;
import com.neademo.api.common.TimeRange;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Whole-fleet views: how current the data is, the summary strip, the trend, and the navigation tree. */
@RestController
@RequestMapping("/api/v1/fleet")
public class FleetController {

    private final FleetStateReader fleetState;
    private final FarmRollupService rollups;

    public FleetController(FleetStateReader fleetState, FarmRollupService rollups) {
        this.fleetState = fleetState;
        this.rollups = rollups;
    }

    @GetMapping("/status")
    public FleetStatus status() {
        FleetState state = fleetState.read();
        return new FleetStatus(state.span().through(), state.span().from(), state.farms().size(),
                state.turbines().size(), state.reportingCount(state.turbines()), FleetStatus.Thresholds.CURRENT);
    }

    @GetMapping("/summary")
    public FleetSummary summary(@RequestParam Instant from, @RequestParam Instant to) {
        Periods periods = rollups.fleetPeriods(TimeRange.of(from, to), fleetState.dataSpan());
        return new FleetSummary(periods.range().from(), periods.range().to(), periods.resolution(),
                periods.current(), periods.previous());
    }

    @GetMapping("/series")
    public Series series(@RequestParam Instant from, @RequestParam Instant to,
                         @RequestParam(defaultValue = "300") int maxPoints) {
        return rollups.series(TimeRange.of(from, to), Params.maxPoints(maxPoints), null, fleetState.dataSpan());
    }

    @GetMapping("/tree")
    public List<FleetTreeFarm> tree() {
        FleetState state = fleetState.read();
        return state.farms().stream()
                .map(farm -> new FleetTreeFarm(farm.getCode(), farm.getName(), state.status(farm),
                        state.turbinesOf(farm).stream()
                                .map(turbine -> new FleetTreeFarm.TurbineNode(turbine.getCode(), state.status(turbine)))
                                .toList()))
                .toList();
    }
}
