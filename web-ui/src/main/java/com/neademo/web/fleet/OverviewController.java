package com.neademo.web.fleet;

import java.util.List;

import com.neademo.web.api.ApiException;
import com.neademo.web.api.FleetStatus;
import com.neademo.web.fleet.FleetApi.Farm;
import com.neademo.web.fleet.FleetApi.FleetSummary;
import com.neademo.web.fleet.FleetApi.Period;
import com.neademo.web.shell.Stat;
import com.neademo.web.shell.TimeRange;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The fleet overview at "/": summary strip, capacity-factor ranking and recent anomalies
 * are rendered here; the trend chart and the farm map are drawn by overview.js.
 */
@Controller
public class OverviewController {

    private static final Logger log = LoggerFactory.getLogger(OverviewController.class);
    private static final int RECENT_ANOMALIES = 10;

    private final FleetApi fleetApi;
    private final StatBuilder stats;

    public OverviewController(FleetApi fleetApi, StatBuilder stats) {
        this.fleetApi = fleetApi;
        this.stats = stats;
    }

    @GetMapping("/")
    public String overview(TimeRange range, FleetStatus fleet, Model model) {
        try {
            FleetSummary summary = fleetApi.summary(range);
            List<Farm> farms = fleetApi.farms(range);

            model.addAttribute("stats", summaryStrip(summary, fleet, range));
            model.addAttribute("ranking", FarmRanking.of(farms));
            model.addAttribute("anomalies", fleetApi.recentAnomalies(range, RECENT_ANOMALIES));
            model.addAttribute("anomalyCount", summary.current().anomalyCount());
        } catch (ApiException e) {
            // The page still renders, with a message where the data would be. The filter
            // bar already says whether the API is down altogether.
            log.warn("Fleet overview could not be loaded: {}", e.getMessage());
            model.addAttribute("loadFailed", true);
        }
        return "overview";
    }

    private List<Stat> summaryStrip(FleetSummary summary, FleetStatus fleet, TimeRange range) {
        Period now = summary.current();
        Period before = summary.previous();
        int notReporting = fleet.turbineCount() - fleet.reportingTurbines();
        return List.of(
                stats.energy(now, before.energyMwh(), range),
                stats.capacityFactor(now, before.capacityFactor(), range),
                stats.reporting(fleet.reportingTurbines(), fleet.turbineCount(), notReporting),
                stats.anomalies(now),
                stats.completeness(now, before.completeness(), range),
                stats.lateShare(now, before.lateShare(), range));
    }
}
