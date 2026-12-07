package com.neademo.web.anomaly;

/** The anomaly types the API detects, with the name shown to people. */
public enum AnomalyType {

    GEARBOX_OVERHEAT("Gearbox overheating"),
    ZERO_OUTPUT_IN_WIND("Zero output in wind"),
    PITCH_SPIKE("Blade pitch spike");

    private final String label;

    AnomalyType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** The label for an API type code; a code this site does not know is shown as it is. */
    public static String labelOf(String code) {
        for (AnomalyType type : values()) {
            if (type.name().equals(code)) {
                return type.label;
            }
        }
        return code;
    }
}
