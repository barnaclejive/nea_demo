package com.neademo.web.shell;

import java.util.Locale;

import com.neademo.web.api.FleetStatus.Thresholds;

/**
 * Every explanation shown by a help marker (the small "i" next to a label; see
 * fragments/help.html). They are all here so that a concept is worded the same on every
 * page and the texts can be reviewed in one place against docs/api_contract.md.
 *
 * In a controller: {@code HelpText.CAPACITY_FACTOR}. In a template, {@link ShellAdvice} puts
 * this class in every page's model as "help": {@code ${help.CAPACITY_FACTOR}} or
 * {@code ${help.bladePitch(fleetStatus.thresholds)}}. (A model attribute and not a bean like
 * "fmt", because Thymeleaf does not allow bean references in a fragment's parameters.)
 * JavaScript never repeats a text: the template puts it in a data attribute.
 *
 * Rules for a text: one to three short sentences, plain words, written for a reader who
 * has never worked with wind turbines. Say what it is, then how it is calculated or why it
 * matters. Texts that quote an anomaly limit take the limits from the API (/fleet/status).
 */
public class HelpText {

    // ---- Sentences shared by several texts, so the definition is identical wherever it appears ----

    private static final String RATED_POWER_IS = "Rated power is the most a turbine is built to produce.";
    private static final String LATE_IS = "A reading is late when it arrived 7 or more minutes after it was measured.";
    private static final String REPORTING_IS = "A turbine is reporting when its latest reading is no more than"
            + " 30 minutes older than the newest reading in the whole fleet.";
    private static final String SEVERITY_BY_TYPE = "Critical: gearbox overheating or zero output in wind."
            + " Warning: a blade pitch spike.";

    // ---- Production ----

    public static final String ENERGY = "The electricity produced in the selected time range, in megawatt-hours (MWh)."
            + " It is added up from the power in every 5-minute reading; a missing reading adds nothing.";

    public static final String ENERGY_OF_EXPECTED = ENERGY
            + " \"Of expected\" compares it with what the measured wind should have produced.";

    public static final String CAPACITY_FACTOR = "How much energy was produced compared with the most the turbines"
            + " could have produced running at full rated power the whole time."
            + " It lets farms of different sizes be compared fairly."
            + " Only readings that were received count, so missing data does not lower it.";

    public static final String CAPACITY_FACTOR_CHANGE = "The change in capacity factor against the period of the same"
            + " length just before the selected range, in percentage points (pts): from 60% to 62% is +2.0 pts.";

    public static final String PREVIOUS_PERIOD_TICK = "The dark tick on each bar is the farm's capacity factor in the"
            + " period of the same length just before the selected range. A bar that ends short of its tick has declined.";

    public static final String RATED_POWER = RATED_POWER_IS
            + " A farm's rated MW is the total for all its turbines (1 MW = 1,000 kW).";

    public static final String RATED_LINE = RATED_POWER_IS
            + " Output that stays flat at this line in strong wind is normal, not a fault.";

    public static final String EXPECTED_POWER = "What a healthy turbine should produce at the measured wind speed."
            + " It comes from one power curve used for every turbine: nothing below about 3 m/s, then rising with the"
            + " wind up to rated power. Actual output well below expected points to a problem rather than light wind.";

    public static final String OUTPUT_TREND = "The solid line is the combined power of the turbines, averaged over each"
            + " hour or day (the note on the right says which). The dashed line is what healthy turbines should produce"
            + " at the measured wind, from one power curve: nothing below about 3 m/s, rising to rated power in strong"
            + " wind. A gap between the lines points to a problem rather than light wind.";

    // ---- Measurements ----

    public static final String POWER = "The electrical power the turbine is producing, in kilowatts (kW). "
            + RATED_POWER_IS;

    public static final String WIND_SPEED = "The wind speed measured at the turbine, in metres per second."
            + " Below about 3 m/s a turbine produces nothing; in strong wind it reaches its rated power.";

    public static final String ROTOR_SPEED = "How fast the blades turn, in revolutions per minute (RPM)."
            + " It rises with the wind; a rotor that barely turns in strong wind means the turbine has stopped.";

    /** Blade pitch, with the anomaly limit the API reports. */
    public static String bladePitch(Thresholds limits) {
        return "The angle of the blades relative to the wind, in degrees. Turbines turn the blades to control power;"
                + " a sudden large angle outside a shutdown is abnormal. A reading at or above "
                + pitchLimit(limits) + " is flagged as a blade pitch spike.";
    }

    /** Gearbox temperature, with the anomaly limit the API reports. */
    public static String gearboxTemperature(Thresholds limits) {
        return "The temperature of the gearbox, which sits between the slow-turning blades and the fast-turning"
                + " generator. A reading at or above " + gearboxLimit(limits) + " is flagged as overheating.";
    }

    public static final String RESOLUTION = "How much time each point on the charts covers. A short range shows every"
            + " 5-minute reading; a longer range shows hourly or daily averages, so the charts stay readable.";

    public static final String BUCKET_MAXIMUM = "An hourly or daily average would hide a short spike."
            + " The dotted line is the highest single reading in each hour or day, so a spike stays visible.";

    // ---- Data quality ----

    public static final String COMPLETENESS = "Readings received divided by readings due."
            + " Each turbine should send one reading every 5 minutes; a lower figure means data is missing,"
            + " so the other figures rest on less evidence.";

    public static final String LATE_SHARE = LATE_IS + " This figure is the share of received readings that were late.";

    public static final String DELAY = "The time between when a reading was measured and when it was received. " + LATE_IS;

    public static final String FLAGS = "Notes on a reading. " + LATE_IS
            + " An anomaly name means the reading falls inside that detected event.";

    public static final String NO_READING = "The turbine should send a reading every 5 minutes, and none was received"
            + " for this time. Missing readings lower data completeness; the charts leave a break rather than guess a value.";

    public static final String REPORTING = REPORTING_IS
            + " It describes the most recent data, not the selected range.";

    public static final String DATA_THROUGH = "\"Data through\" is the time of the newest reading."
            + " The data is synthetic and historical, so this time, not the clock, is treated as \"now\":"
            + " ranges such as 24h end there. " + REPORTING_IS;

    public static final String STATUS = "Status describes the last hour of data, not the selected range."
            + " Critical (square): a critical anomaly in that hour. Warning (triangle): a warning anomaly,"
            + " or a turbine that is not reporting. OK (circle): neither.";

    public static final String FARM_MAP = "Each marker is a farm, placed by its longitude and latitude;"
            + " a bigger marker means more turbines. Its shape and color show the farm's status.";

    // ---- Anomalies ----

    public static final String ANOMALY = "An anomaly is a run of readings from one turbine that broke a detection rule."
            + " Events are counted if they started in the selected range;"
            + " abnormal readings no more than 10 minutes apart form one event.";

    public static final String ANOMALIES_IN_RANGE = ANOMALY + " " + SEVERITY_BY_TYPE;

    public static final String SEVERITY = "How serious an anomaly is; it is set by the type of anomaly. " + SEVERITY_BY_TYPE;

    public static final String ANOMALY_DURATION = "The time from the first abnormal reading to the last, plus 5 minutes"
            + " for the last reading itself. Abnormal readings no more than 10 minutes apart count as one event.";

    public static final String ANOMALY_PEAK = "The most extreme value in the event: the highest gearbox temperature"
            + " or blade angle. For zero output in wind it is the power, 0 kW.";

    public static String gearboxOverheat(Thresholds limits) {
        return "The gearbox ran too hot, which risks damage. Detected when the " + gearboxRule(limits)
                + ". Severity: critical.";
    }

    public static String pitchSpike(Thresholds limits) {
        return "The blades suddenly turned to a steep angle, which cuts power. Detected when the " + pitchRule(limits)
                + ". Severity: warning.";
    }

    public static String zeroOutput(Thresholds limits) {
        return "The turbine produced nothing although the wind was strong enough to generate power."
                + " Detected when " + zeroOutputRule(limits) + ". Severity: critical.";
    }

    /** The text for an anomaly type code from the API; null (no marker) for a type this site does not know. */
    public static String anomalyType(String type, Thresholds limits) {
        return switch (type) {
            case "GEARBOX_OVERHEAT" -> gearboxOverheat(limits);
            case "PITCH_SPIKE" -> pitchSpike(limits);
            case "ZERO_OUTPUT_IN_WIND" -> zeroOutput(limits);
            default -> null;
        };
    }

    /** The three detection rules in one text, for a "Type" column heading. */
    public static String anomalyTypes(Thresholds limits) {
        return "Gearbox overheating: " + gearboxRule(limits) + ". Blade pitch spike: " + pitchRule(limits)
                + ". Zero output in wind: " + zeroOutputRule(limits) + ".";
    }

    /** For the shaded anomaly bands on the turbine charts. */
    public static String anomalyBand(Thresholds limits) {
        return "A shaded band marks readings that broke a detection rule. " + anomalyTypes(limits);
    }

    // ---- The rules, with the API's limits; "the limit" when the API did not give them ----

    private static String gearboxRule(Thresholds limits) {
        return "gearbox temperature is at or above " + gearboxLimit(limits);
    }

    private static String pitchRule(Thresholds limits) {
        return "blade pitch is at or above " + pitchLimit(limits);
    }

    private static String zeroOutputRule(Thresholds limits) {
        return "power is 0 kW while the wind is at or above "
                + (limits == null ? "the limit" : number(limits.zeroOutputMinWindMs()) + " m/s");
    }

    private static String gearboxLimit(Thresholds limits) {
        return limits == null ? "the limit" : number(limits.gearboxTempC()) + " °C";
    }

    private static String pitchLimit(Thresholds limits) {
        return limits == null ? "the limit" : number(limits.pitchDeg()) + "°";
    }

    /** 105.0 is "105"; 6.5 stays "6.5". */
    private static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.US, "%s", value);
    }
}
