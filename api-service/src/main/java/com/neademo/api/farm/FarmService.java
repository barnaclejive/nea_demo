package com.neademo.api.farm;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.neademo.api.anomaly.AnomalyCounts;
import com.neademo.api.anomaly.AnomalyQueries;
import com.neademo.api.common.FleetState;
import com.neademo.api.common.FleetStateReader;
import com.neademo.api.common.NotFoundException;
import com.neademo.api.common.Numbers;
import com.neademo.api.common.Resolution;
import com.neademo.api.common.TimeRange;
import com.neademo.api.fleet.FarmRollupService;
import com.neademo.api.fleet.FarmRollupService.FarmFigures;
import com.neademo.api.fleet.Series;
import com.neademo.api.model.Farm;
import com.neademo.api.model.Turbine;
import com.neademo.api.turbine.TurbineRollupQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Farm comparison, one farm's trend, and the turbines within a farm. */
@Service
@Transactional(readOnly = true)
public class FarmService {

    private final FleetStateReader fleetState;
    private final FarmRollupService farmRollups;
    private final TurbineRollupQueries turbineRollups;
    private final AnomalyQueries anomalies;

    public FarmService(FleetStateReader fleetState, FarmRollupService farmRollups,
                       TurbineRollupQueries turbineRollups, AnomalyQueries anomalies) {
        this.fleetState = fleetState;
        this.farmRollups = farmRollups;
        this.turbineRollups = turbineRollups;
        this.anomalies = anomalies;
    }

    /** Every farm, sorted by code. */
    public List<FarmSummary> farms(TimeRange range) {
        FleetState state = fleetState.read();
        return summaries(state, state.farms(), range);
    }

    public FarmSummary farm(String code, TimeRange range) {
        FleetState state = fleetState.read();
        return summaries(state, List.of(find(state, code)), range).getFirst();
    }

    public Series series(String code, TimeRange range, int maxPoints) {
        FleetState state = fleetState.read();
        return farmRollups.series(range, maxPoints, find(state, code).getId(), state.span());
    }

    /** A page of the farm's turbines. Figures for the range come from the turbine rollups of just that page. */
    public TurbinePage turbines(String code, TimeRange requested, int page, int size) {
        FleetState state = fleetState.read();
        Farm farm = find(state, code);
        List<Turbine> all = state.turbinesOf(farm);
        List<Turbine> onPage = all.stream().skip((long) page * size).limit(size).toList();

        // Same rule as the farm figures: hourly rollups for short ranges, daily for long ones.
        Resolution resolution = Resolution.forFarms(requested);
        TimeRange range = resolution.widen(requested);
        Map<Integer, TurbineRollupQueries.Totals> totals =
                turbineRollups.totals(resolution, onPage.stream().map(Turbine::getId).toList(), range);
        Map<Integer, AnomalyCounts> anomalyCounts = anomalies.countsByTurbine(farm.getId(), range);
        long dueReadings = state.span().dueSlots(range.from(), range.to());

        List<TurbinePage.Row> rows = onPage.stream().map(turbine -> {
            TurbineRollupQueries.Totals sums = totals.getOrDefault(turbine.getId(),
                    new TurbineRollupQueries.Totals(0, 0, 0));
            return new TurbinePage.Row(turbine.getCode(), turbine.getRatedPowerKw(), state.status(turbine),
                    state.latest(turbine), Numbers.ratio(sums.powerSumKw(), sums.ratedPowerSumKw()),
                    Numbers.ratio(sums.readings(), dueReadings),
                    anomalyCounts.getOrDefault(turbine.getId(), AnomalyCounts.NONE).total());
        }).toList();
        return new TurbinePage(rows, page, size, all.size());
    }

    private List<FarmSummary> summaries(FleetState state, List<Farm> farms, TimeRange range) {
        Map<Integer, FarmFigures> figures = farmRollups.farmFigures(range, state.span(),
                farms.stream().map(Farm::getId).toList());
        return farms.stream().map(farm -> {
            List<Turbine> turbines = state.turbinesOf(farm);
            BigDecimal ratedPowerKw = turbines.stream().map(Turbine::getRatedPowerKw)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            FarmFigures farmFigures = figures.get(farm.getId());
            return new FarmSummary(farm.getCode(), farm.getName(), farm.getLatitude(), farm.getLongitude(),
                    turbines.size(), state.reportingCount(turbines), ratedPowerKw, state.status(farm),
                    farmFigures.current(), farmFigures.previousCapacityFactor());
        }).toList();
    }

    private static Farm find(FleetState state, String code) {
        return state.farms().stream().filter(farm -> farm.getCode().equals(code)).findFirst()
                .orElseThrow(() -> new NotFoundException("No farm with code " + code));
    }
}
