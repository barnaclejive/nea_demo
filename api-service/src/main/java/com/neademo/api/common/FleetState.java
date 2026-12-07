package com.neademo.api.common;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.neademo.api.model.Farm;
import com.neademo.api.model.Turbine;
import com.neademo.api.model.TurbineLatest;

/**
 * What the fleet looks like "now" (at the end of the data): every farm and
 * turbine, each turbine's latest reading, and which turbines have an anomaly in
 * the last hour. Holds the status rule in one place:
 *
 * <ul>
 *   <li>CRITICAL: a critical anomaly overlaps the last hour.</li>
 *   <li>WARNING: a warning anomaly overlaps the last hour, or the turbine is not
 *       reporting (for a farm: at least one of its turbines is not reporting).</li>
 *   <li>OK: otherwise.</li>
 * </ul>
 *
 * @param farms    sorted by code
 * @param turbines sorted by code, each with its farm loaded
 */
public record FleetState(DataSpan span, List<Farm> farms, List<Turbine> turbines,
                         Map<Integer, TurbineLatest> latestByTurbineId,
                         Set<Integer> criticalTurbineIds, Set<Integer> warningTurbineIds) {

    /** Status looks at this much time before the end of the data. */
    public static final Duration STATUS_WINDOW = Duration.ofHours(1);

    /** A turbine is reporting if its latest reading is this close to the end of the data. */
    public static final Duration REPORTING_WITHIN = Duration.ofMinutes(30);

    public List<Turbine> turbinesOf(Farm farm) {
        return turbines.stream().filter(turbine -> turbine.getFarm().getId().equals(farm.getId())).toList();
    }

    public LatestReading latest(Turbine turbine) {
        return LatestReading.of(latestByTurbineId.get(turbine.getId()));
    }

    public boolean isReporting(Turbine turbine) {
        TurbineLatest latest = latestByTurbineId.get(turbine.getId());
        return latest != null && !latest.getTs().isBefore(span.through().minus(REPORTING_WITHIN));
    }

    public long reportingCount(List<Turbine> some) {
        return some.stream().filter(this::isReporting).count();
    }

    public Status status(Turbine turbine) {
        if (criticalTurbineIds.contains(turbine.getId())) {
            return Status.CRITICAL;
        }
        if (warningTurbineIds.contains(turbine.getId()) || !isReporting(turbine)) {
            return Status.WARNING;
        }
        return Status.OK;
    }

    public Status status(Farm farm) {
        List<Status> statuses = turbinesOf(farm).stream().map(this::status).toList();
        if (statuses.contains(Status.CRITICAL)) {
            return Status.CRITICAL;
        }
        // A turbine that is not reporting is WARNING itself, so this covers both warning cases.
        return statuses.contains(Status.WARNING) ? Status.WARNING : Status.OK;
    }
}
