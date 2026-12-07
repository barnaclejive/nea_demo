package com.neademo.web.anomaly;

import java.time.Instant;

/**
 * One detected anomaly event, as the API returns it (docs/api_contract.md, "Anomaly").
 * {@code peakValue} is the worst reading of the event: the temperature, the pitch angle,
 * or the (zero) power. {@code contextValue} may be null.
 */
public record Anomaly(long id, String turbineCode, String farmCode, String farmName, String type, String severity,
                      Instant startedAt, Instant endedAt, Integer durationMinutes, Integer readingCount,
                      Double peakValue, String peakUnit, Double contextValue, String description) {

    /** "Gearbox overheating" for GEARBOX_OVERHEAT. */
    public String typeLabel() {
        return AnomalyType.labelOf(type);
    }

    /** The unit as it follows the peak value: "°" directly, others after a space (" °C", " kW"). */
    public String peakUnitSuffix() {
        if (peakValue == null || peakUnit == null) {
            return "";
        }
        return peakUnit.equals("°") ? peakUnit : " " + peakUnit;
    }
}
