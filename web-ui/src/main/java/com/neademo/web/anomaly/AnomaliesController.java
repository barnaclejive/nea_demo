package com.neademo.web.anomaly;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.neademo.web.anomaly.AnomalyApi.AnomalyPage;
import com.neademo.web.anomaly.AnomalyApi.AnomalySummary;
import com.neademo.web.api.ApiException;
import com.neademo.web.api.FleetStatus;
import com.neademo.web.shell.Format;
import com.neademo.web.shell.HelpText;
import com.neademo.web.shell.Stat;
import com.neademo.web.shell.TimeRange;
import com.neademo.web.turbine.TurbineApi;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriUtils;

/**
 * The Anomalies page: every detected event in the time range, filtered by farm, turbine,
 * type and severity. The range and the filters live in the URL, so a view can be shared,
 * and other pages link here with a filter already set (/anomalies?range=7d&turbine=TURB014).
 */
@Controller
public class AnomaliesController {

    static final int PAGE_SIZE = 50;

    private final AnomalyApi anomalies;
    private final TurbineApi turbines;
    private final Format fmt;

    public AnomaliesController(AnomalyApi anomalies, TurbineApi turbines, Format fmt) {
        this.anomalies = anomalies;
        this.turbines = turbines;
        this.fmt = fmt;
    }

    @GetMapping("/anomalies")
    public String anomalies(TimeRange range, FleetStatus fleet,
                            @RequestParam(required = false) String farm,
                            @RequestParam(required = false) String turbine,
                            @RequestParam(required = false) String type,
                            @RequestParam(required = false) String severity,
                            @RequestParam(required = false) String cursor,
                            Model model) {
        AnomalyFilters filters = AnomalyFilters.of(farm, turbine, type, severity);
        String linkQuery = range.query() + filters.query();

        model.addAttribute("chosen", filters); // not "filters": the filter bar fragment has a parameter of that name
        model.addAttribute("types", AnomalyType.values());
        model.addAttribute("farms", farmsForFilter());
        model.addAttribute("firstPageUrl", cursor == null ? null : "/anomalies?" + linkQuery);
        model.addAttribute("exportUrl", "/ui/data/anomalies.csv?" + range.apiQuery() + filters.query());

        try {
            AnomalySummary summary = anomalies.summary(range, filters);
            AnomalyPage page = anomalies.page(range, filters, cursor, PAGE_SIZE);
            model.addAttribute("stats", stats(summary, fleet.thresholds()));
            model.addAttribute("matching", matching(summary, filters));
            model.addAttribute("items", page.items());
            model.addAttribute("nextCursor", page.nextCursor());
            model.addAttribute("nextUrl", page.nextCursor() == null ? null
                    : "/anomalies?" + linkQuery + "&cursor=" + UriUtils.encode(page.nextCursor(), StandardCharsets.UTF_8));
        } catch (ApiException e) {
            // The page still renders, with its filters, so the user can correct them or retry.
            model.addAttribute("problem", problem(e));
        }
        return "anomalies";
    }

    /** The farm drop-down's options. Without them the page is still usable, so a failure is not fatal. */
    private List<TurbineApi.TreeFarm> farmsForFilter() {
        try {
            return turbines.fleetTree();
        } catch (ApiException e) {
            return List.of();
        }
    }

    /** The counts, each with its explanation; the anomaly limits quoted there come from the API. */
    private List<Stat> stats(AnomalySummary summary, FleetStatus.Thresholds limits) {
        List<Stat> stats = new ArrayList<>();
        stats.add(new Stat("Anomalies", fmt.number(summary.total(), 0), null, "all types and severities",
                HelpText.ANOMALY));
        stats.add(new Stat("Critical", fmt.number(summary.severity("CRITICAL"), 0), null, null, HelpText.SEVERITY));
        stats.add(new Stat("Warning", fmt.number(summary.severity("WARNING"), 0), null, null, HelpText.SEVERITY));
        for (AnomalyType type : AnomalyType.values()) {
            stats.add(new Stat(type.label(), fmt.number(summary.type(type.name()), 0), null, null,
                    HelpText.anomalyType(type.name(), limits)));
        }
        return stats;
    }

    /**
     * How many events match all the filters, for the "50 of 227" label. The summary counts by
     * type and by severity separately, so with both filters set the count is not known (null).
     */
    private static Integer matching(AnomalySummary summary, AnomalyFilters filters) {
        if (filters.type() != null && filters.severity() != null) {
            return null;
        }
        if (filters.type() != null) {
            return summary.type(filters.type());
        }
        if (filters.severity() != null) {
            return summary.severity(filters.severity());
        }
        return summary.total();
    }

    private static String problem(ApiException e) {
        if (e.notFound()) {
            return "No farm or turbine has the code given in the filters.";
        }
        if (e.status() == 400) {
            return "The API rejected these filters. Check the type, severity and time range.";
        }
        return "The API is unavailable. Anomalies cannot be shown; try again in a moment.";
    }
}
