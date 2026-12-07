package com.neademo.api.common;

/** Rounding for calculated figures, so responses do not carry floating-point noise. */
public final class Numbers {

    /** kW summed over 5-minute readings, to MWh: x 5 minutes / 60 / 1000. */
    private static final double MWH_PER_KW_READING = 5.0 / 60.0 / 1000.0;

    private Numbers() {
    }

    public static double round(double value, int places) {
        double scale = Math.pow(10, places);
        return Math.round(value * scale) / scale;
    }

    /** A ratio to four decimal places, or null when there is nothing to divide by. */
    public static Double ratio(double part, double whole) {
        return whole == 0 ? null : round(part / whole, 4);
    }

    /** An average to one decimal place (the precision of the measurements), or null with no data. */
    public static Double average(double sum, double count) {
        return count == 0 ? null : round(sum / count, 1);
    }

    /** Energy in MWh from a sum of 5-minute power readings in kW; null with no readings. */
    public static Double energyMwh(double powerSumKw, long readings) {
        return readings == 0 ? null : round(powerSumKw * MWH_PER_KW_READING, 3);
    }
}
