package com.neademo.web.fleet;

import com.neademo.web.fleet.FleetApi.Period;
import com.neademo.web.shell.Format;
import com.neademo.web.shell.HelpText;
import com.neademo.web.shell.Stat;
import com.neademo.web.shell.TimeRange;

import org.springframework.stereotype.Component;

/**
 * Builds the figures of the summary strip from a {@link Period}, so the fleet overview and
 * the farm page word them the same way. A missing figure shows as a dash, and a change
 * against the previous period is only mentioned when both values exist. Each figure
 * carries its explanation from {@link HelpText} for the "i" marker next to its label.
 */
@Component
public class StatBuilder {

    private final Format fmt;

    public StatBuilder(Format fmt) {
        this.fmt = fmt;
    }

    public Stat energy(Period now, Double previousMwh, TimeRange range) {
        return new Stat("Energy", fmt.number(now.energyMwh(), 0), "MWh",
                change(fmt.changePercent(now.energyMwh(), previousMwh), range), HelpText.ENERGY);
    }

    /** Energy without a previous value: how it compares with what the wind should have given. */
    public Stat energyAgainstExpected(Period now) {
        Double energy = now.energyMwh();
        Double expected = now.expectedEnergyMwh();
        String note = energy == null || expected == null || expected == 0 ? null
                : fmt.percent(energy / expected, 1) + "% of expected";
        return new Stat("Energy", fmt.number(energy, 0), "MWh", note, HelpText.ENERGY_OF_EXPECTED);
    }

    public Stat capacityFactor(Period now, Double previousRatio, TimeRange range) {
        return new Stat("Capacity factor", fmt.percent(now.capacityFactor(), 1), "%",
                change(fmt.changePoints(now.capacityFactor(), previousRatio), range), HelpText.CAPACITY_FACTOR);
    }

    /** Reporting describes the latest data, not the selected range. */
    public Stat reporting(int reporting, int total, int notReporting) {
        if (total == 0) {
            return new Stat("Turbines reporting", Format.NO_VALUE, null, null, HelpText.REPORTING);
        }
        return new Stat("Turbines reporting", fmt.number(reporting, 0), "of " + fmt.number(total, 0),
                notReporting == 0 ? "all reporting" : notReporting + " not reporting (30+ min silent)",
                HelpText.REPORTING);
    }

    public Stat anomalies(Period now) {
        String note = now.criticalCount() == null ? null
                : fmt.number(now.criticalCount(), 0) + " critical · " + fmt.number(now.warningCount(), 0) + " warning";
        return new Stat("Anomalies in range", fmt.number(now.anomalyCount(), 0), null, note, HelpText.ANOMALIES_IN_RANGE);
    }

    public Stat completeness(Period now, Double previousRatio, TimeRange range) {
        String change = change(fmt.changePoints(now.completeness(), previousRatio), range);
        return new Stat("Data completeness", fmt.percent(now.completeness(), 1), "%",
                change != null ? change : "received of expected", HelpText.COMPLETENESS);
    }

    public Stat lateShare(Period now, Double previousRatio, TimeRange range) {
        String change = change(fmt.changePoints(now.lateShare(), previousRatio), range);
        return new Stat("Late readings", fmt.percent(now.lateShare(), 1), "%",
                change != null ? change : "7+ min after measurement", HelpText.LATE_SHARE);
    }

    /** "+2.0 pts vs previous 24h", or null when there is no change to report. */
    private static String change(String change, TimeRange range) {
        return change == null ? null : change + " " + range.comparisonLabel();
    }
}
