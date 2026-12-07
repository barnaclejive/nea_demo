package com.neademo.api.turbine;

import java.math.BigDecimal;

import com.neademo.api.common.LatestReading;
import com.neademo.api.common.Status;

/** One turbine as it is "now" (at the end of the data). {@code latest} is null if it has never reported. */
public record TurbineDetail(String code, String farmCode, String farmName, BigDecimal latitude, BigDecimal longitude,
                            BigDecimal ratedPowerKw, Status status, LatestReading latest) {
}
