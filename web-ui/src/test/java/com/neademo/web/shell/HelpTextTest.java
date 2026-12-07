package com.neademo.web.shell;

import static org.assertj.core.api.Assertions.assertThat;

import com.neademo.web.api.FleetStatus.Thresholds;

import org.junit.jupiter.api.Test;

/** The explanations that quote an anomaly limit use the limits the API reports, not fixed numbers. */
class HelpTextTest {

    static final Thresholds LIMITS = new Thresholds(110, 22.5, 6);

    @Test
    void anomalyTextsQuoteTheApisLimits() {
        assertThat(HelpText.gearboxOverheat(LIMITS)).contains("at or above 110 °C").contains("critical");
        assertThat(HelpText.pitchSpike(LIMITS)).contains("at or above 22.5°").contains("warning");
        assertThat(HelpText.zeroOutput(LIMITS)).contains("at or above 6 m/s").contains("critical");
        assertThat(HelpText.anomalyTypes(LIMITS)).contains("110 °C", "22.5°", "6 m/s");
        assertThat(HelpText.bladePitch(LIMITS)).contains("22.5°");
        assertThat(HelpText.gearboxTemperature(LIMITS)).contains("110 °C");
    }

    @Test
    void withoutLimitsTheTextsStillRead() {
        assertThat(HelpText.gearboxOverheat(null)).contains("at or above the limit");
        assertThat(HelpText.anomalyTypes(null)).doesNotContain("null");
    }

    @Test
    void eachAnomalyTypeHasItsOwnTextAndAnUnknownTypeHasNone() {
        assertThat(HelpText.anomalyType("GEARBOX_OVERHEAT", LIMITS)).isEqualTo(HelpText.gearboxOverheat(LIMITS));
        assertThat(HelpText.anomalyType("PITCH_SPIKE", LIMITS)).isEqualTo(HelpText.pitchSpike(LIMITS));
        assertThat(HelpText.anomalyType("ZERO_OUTPUT_IN_WIND", LIMITS)).isEqualTo(HelpText.zeroOutput(LIMITS));
        assertThat(HelpText.anomalyType("SOMETHING_NEW", LIMITS)).isNull();
    }
}
