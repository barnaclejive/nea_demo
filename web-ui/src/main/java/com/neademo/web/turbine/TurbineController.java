package com.neademo.web.turbine;

import java.time.Duration;
import java.util.List;

import com.neademo.web.anomaly.AnomalyApi;
import com.neademo.web.anomaly.AnomalyApi.AnomalyPage;
import com.neademo.web.anomaly.AnomalyFilters;
import com.neademo.web.api.ApiException;
import com.neademo.web.api.FleetStatus;
import com.neademo.web.shell.Format;
import com.neademo.web.shell.HelpText;
import com.neademo.web.shell.Stat;
import com.neademo.web.shell.TimeRange;
import com.neademo.web.turbine.TurbineApi.Latest;
import com.neademo.web.turbine.TurbineApi.ReadingPage;
import com.neademo.web.turbine.TurbineApi.TreeFarm;
import com.neademo.web.turbine.TurbineApi.Turbine;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * The turbine drill-down: the fleet tree, the turbine's header and latest reading, its
 * anomalies in the range and the first page of raw readings. The three charts and the
 * older pages of readings are loaded by turbine.js.
 *
 * An unknown turbine code, or an API that is down, is not caught here: the shell shows
 * its "Not found" or "API unavailable" page.
 */
@Controller
public class TurbineController {

    static final int READINGS_PAGE_SIZE = 50;
    static final int ANOMALIES_SHOWN = 8;
    /** As the API defines them: late is 7 minutes or more; reporting is within 30 minutes of the newest data. */
    static final long LATE_AFTER_MINUTES = 7;
    static final Duration REPORTING_WINDOW = Duration.ofMinutes(30);

    private final TurbineApi turbines;
    private final AnomalyApi anomalies;
    private final Format fmt;

    public TurbineController(TurbineApi turbines, AnomalyApi anomalies, Format fmt) {
        this.turbines = turbines;
        this.anomalies = anomalies;
        this.fmt = fmt;
    }

    /** The landing page: the fleet tree to pick a turbine from, and nothing selected yet. */
    @GetMapping("/turbines")
    public String turbines(Model model) {
        model.addAttribute("tree", fleetTree());
        return "turbines";
    }

    @GetMapping("/turbines/{code}")
    public String turbine(@PathVariable String code, TimeRange range, FleetStatus fleet, Model model) {
        Turbine turbine = turbines.turbine(code);
        AnomalyFilters thisTurbine = AnomalyFilters.forTurbine(turbine.code());
        AnomalyPage anomalyPage = anomalies.page(range, thisTurbine, null, ANOMALIES_SHOWN);
        ReadingPage readings = turbines.readings(turbine.code(), range, READINGS_PAGE_SIZE);

        model.addAttribute("turbine", turbine);
        model.addAttribute("tree", fleetTree());
        addLatestReadingFacts(turbine.latest(), fleet, model);
        model.addAttribute("latestStats", latestStats(turbine, fleet.thresholds()));
        model.addAttribute("anomalies", anomalyPage.items());
        model.addAttribute("anomalyCount", anomalies.summary(range, thisTurbine).total());
        model.addAttribute("anomaliesUrl", "/anomalies?" + range.query() + thisTurbine.query());
        model.addAttribute("readingRows", ReadingRow.of(readings.items()));
        model.addAttribute("readingCount", readings.items().size());
        model.addAttribute("readingsCursor", readings.nextCursor());
        model.addAttribute("exportUrl",
                "/ui/data/turbines/" + turbine.code() + "/readings.csv?" + range.apiQuery());
        return "turbine";
    }

    /** How late the latest reading arrived, and whether the turbine counts as reporting (see the API contract). */
    private static void addLatestReadingFacts(Latest latest, FleetStatus fleet, Model model) {
        if (latest == null || latest.ts() == null) {
            model.addAttribute("reporting", false);
            return;
        }
        if (latest.receivedAt() != null) {
            long delayMinutes = Duration.between(latest.ts(), latest.receivedAt()).toMinutes();
            model.addAttribute("latestDelayMinutes", delayMinutes);
            model.addAttribute("latestLate", delayMinutes >= LATE_AFTER_MINUTES);
        }
        model.addAttribute("reporting", fleet.dataThrough() == null
                || !latest.ts().isBefore(fleet.dataThrough().minus(REPORTING_WINDOW)));
    }

    /** The page is still useful without the tree, so its failure is not fatal. */
    private List<TreeFarm> fleetTree() {
        try {
            return turbines.fleetTree();
        } catch (ApiException e) {
            return List.of();
        }
    }

    /** The five measurements of the latest reading; a value over its anomaly limit says so. */
    private List<Stat> latestStats(Turbine turbine, FleetStatus.Thresholds limits) {
        Latest latest = turbine.latest() != null ? turbine.latest()
                : new Latest(null, null, null, null, null, null, null);
        return List.of(
                new Stat("Power", fmt.number(latest.powerKw(), 1), "kW",
                        "rated " + fmt.number(turbine.ratedPowerKw(), 0) + " kW", HelpText.POWER),
                new Stat("Wind speed", fmt.number(latest.windMs(), 1), "m/s", null, HelpText.WIND_SPEED),
                new Stat("Rotor speed", fmt.number(latest.rotorRpm(), 1), "RPM", null, HelpText.ROTOR_SPEED),
                new Stat("Blade pitch", fmt.number(latest.pitchDeg(), 1), "°",
                        limits == null ? null : limitNote(latest.pitchDeg(), limits.pitchDeg(), "°"),
                        HelpText.bladePitch(limits)),
                new Stat("Gearbox temperature", fmt.number(latest.gearboxTempC(), 1), "°C",
                        limits == null ? null : limitNote(latest.gearboxTempC(), limits.gearboxTempC(), " °C"),
                        HelpText.gearboxTemperature(limits)));
    }

    private String limitNote(Double value, double limit, String unit) {
        String text = "limit " + fmt.number(limit, 0) + unit;
        return value != null && value >= limit ? "AT OR ABOVE " + text : text;
    }
}
