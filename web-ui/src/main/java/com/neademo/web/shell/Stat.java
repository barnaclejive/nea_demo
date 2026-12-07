package com.neademo.web.shell;

/**
 * One figure in the summary strip (fragments/statstrip.html). All parts are ready-to-show
 * text; use {@link Format} to produce them. {@code unit}, {@code note} and {@code help} may be null.
 *
 * @param label what the figure is: "Capacity factor"
 * @param value the figure itself: "67.1"
 * @param unit  shown small after the value: "%", "MW", "of 316"
 * @param note  the line beneath, usually the change against the previous period: "+2.0 pts vs previous 24h"
 * @param help  the explanation behind the "i" marker next to the label, from {@link HelpText}; null for no marker
 */
public record Stat(String label, String value, String unit, String note, String help) {

    /** A figure without a help marker. */
    public Stat(String label, String value, String unit, String note) {
        this(label, value, unit, note, null);
    }
}
