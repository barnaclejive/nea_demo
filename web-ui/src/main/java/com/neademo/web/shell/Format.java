package com.neademo.web.shell;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Component;

/**
 * Number and time formatting shared by controllers and templates, so figures look the same
 * everywhere (and the same as app.js formats them in the browser). In a template:
 * {@code ${@fmt.percent(farm.capacityFactor, 1)}}. Times are always UTC. A null value,
 * which in the API means "no data", is shown as a dash, never as 0.
 */
@Component("fmt")
public class Format {

    public static final String NO_VALUE = "–";

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter SHORT_DATE_TIME =
            DateTimeFormatter.ofPattern("MMM d HH:mm", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    /** 12345.678 with 1 decimal is "12,345.7". */
    public String number(Number value, int decimals) {
        return value == null ? NO_VALUE : String.format(Locale.US, "%,." + decimals + "f", value.doubleValue());
    }

    /** A 0-to-1 ratio as a percentage without the sign: 0.671 with 1 decimal is "67.1". */
    public String percent(Number ratio, int decimals) {
        return ratio == null ? NO_VALUE : number(ratio.doubleValue() * 100, decimals);
    }

    /** "2026-12-06 20:25" (UTC). */
    public String dateTime(Instant instant) {
        return instant == null ? NO_VALUE : DATE_TIME.format(instant);
    }

    /** "Dec 6 20:25" (UTC). */
    public String shortDateTime(Instant instant) {
        return instant == null ? NO_VALUE : SHORT_DATE_TIME.format(instant);
    }

    /** Relative change between two amounts: 742 against 720 is "+3.1%". Null if either is missing or previous is 0. */
    public String changePercent(Number current, Number previous) {
        if (current == null || previous == null || previous.doubleValue() == 0) {
            return null;
        }
        double change = (current.doubleValue() - previous.doubleValue()) / Math.abs(previous.doubleValue()) * 100;
        return String.format(Locale.US, "%+.1f%%", change);
    }

    /** Difference between two 0-to-1 ratios in percentage points: 0.671 against 0.651 is "+2.0 pts". */
    public String changePoints(Number currentRatio, Number previousRatio) {
        if (currentRatio == null || previousRatio == null) {
            return null;
        }
        return String.format(Locale.US, "%+.1f pts", (currentRatio.doubleValue() - previousRatio.doubleValue()) * 100);
    }
}
