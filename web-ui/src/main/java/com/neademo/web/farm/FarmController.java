package com.neademo.web.farm;

import java.time.Duration;
import java.util.List;

import com.neademo.web.api.FleetStatus;
import com.neademo.web.fleet.FleetApi;
import com.neademo.web.fleet.FleetApi.Farm;
import com.neademo.web.fleet.FleetApi.Period;
import com.neademo.web.fleet.FleetApi.TurbinePage;
import com.neademo.web.fleet.StatBuilder;
import com.neademo.web.shell.Stat;
import com.neademo.web.shell.TimeRange;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * One farm at "/farms/{code}": summary strip and a paged turbine table, rendered here; the
 * trend chart is drawn by farm.js. API failures are left to the shell: an unknown farm
 * code becomes its "Not found" page, an API that is down its "API unavailable" page.
 */
@Controller
public class FarmController {

    public static final int PAGE_SIZE = 25;

    /** A turbine is reporting if its latest reading is this close to the end of the data (API contract). */
    private static final Duration REPORTING_WINDOW = Duration.ofMinutes(30);

    private final FleetApi fleetApi;
    private final StatBuilder stats;

    public FarmController(FleetApi fleetApi, StatBuilder stats) {
        this.fleetApi = fleetApi;
        this.stats = stats;
    }

    @GetMapping("/farms/{code}")
    public String farm(@PathVariable String code, @RequestParam(defaultValue = "0") int page,
                       TimeRange range, FleetStatus fleet, Model model) {
        int pageIndex = Math.max(page, 0);
        Farm farm = fleetApi.farm(code, range);
        TurbinePage turbines = fleetApi.turbines(farm.code(), range, pageIndex, PAGE_SIZE);

        model.addAttribute("farm", farm);
        model.addAttribute("stats", summaryStrip(farm, range));
        model.addAttribute("turbines", turbines.items());
        // Latest readings older than this are marked "not reporting" in the table.
        model.addAttribute("reportingSince",
                fleet.hasData() ? fleet.dataThrough().minus(REPORTING_WINDOW) : null);

        int first = pageIndex * PAGE_SIZE;
        int last = first + turbines.items().size();
        String pageLink = "/farms/" + farm.code() + "?" + range.query() + "&page=";
        model.addAttribute("pageLabel", turbines.items().isEmpty()
                ? "0 of " + turbines.total()
                : (first + 1) + "–" + last + " of " + turbines.total());
        model.addAttribute("prevUrl", pageIndex > 0 ? pageLink + (pageIndex - 1) : null);
        model.addAttribute("nextUrl", last < turbines.total() ? pageLink + (pageIndex + 1) : null);
        return "farm";
    }

    private List<Stat> summaryStrip(Farm farm, TimeRange range) {
        Period now = farm.current();
        // The API gives a farm's previous capacity factor only, so the other figures have no change line.
        return List.of(
                stats.energyAgainstExpected(now),
                stats.capacityFactor(now, farm.previousCapacityFactor(), range),
                stats.reporting(farm.reportingTurbines(), farm.turbineCount(), farm.notReportingTurbines()),
                stats.anomalies(now),
                stats.completeness(now, null, range),
                stats.lateShare(now, null, range));
    }
}
