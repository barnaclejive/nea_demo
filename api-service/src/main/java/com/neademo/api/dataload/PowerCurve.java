package com.neademo.api.dataload;

/**
 * The power a healthy turbine is expected to produce at a given wind speed, as a
 * fraction of its rated power. Comparing actual with expected output is what
 * separates "low output because the wind is light" from "low output because
 * something is wrong".
 *
 * Assumption: one curve for every turbine model, matching how the synthetic data
 * is generated (linear between cut-in and rated speed). A real fleet would hold
 * the manufacturer's curve per turbine model.
 */
public final class PowerCurve {

    public static final double CUT_IN_WIND_MS = 3.0;
    public static final double RAMP_END_WIND_MS = 6.0;
    public static final double BASE_FRACTION = 0.152;
    public static final double FRACTION_PER_MS = 0.060;

    private PowerCurve() {
    }

    public static double expectedKw(double windMs, double ratedKw) {
        if (windMs <= CUT_IN_WIND_MS) {
            return 0.0;
        }
        double ramp = Math.min(1.0, (windMs - CUT_IN_WIND_MS) / (RAMP_END_WIND_MS - CUT_IN_WIND_MS));
        return Math.min(ratedKw, ratedKw * (BASE_FRACTION + FRACTION_PER_MS * windMs) * ramp);
    }

    /** The same calculation as a SQL expression, for the rollup statements. */
    static String sql(String wind, String rated) {
        return ("CASE WHEN %1$s <= %3$s THEN 0 ELSE LEAST(%2$s, %2$s * (%5$s + %6$s * %1$s) "
                + "* LEAST(1, (%1$s - %3$s) / (%4$s - %3$s))) END")
                .formatted(wind, rated, CUT_IN_WIND_MS, RAMP_END_WIND_MS, BASE_FRACTION, FRACTION_PER_MS);
    }
}
