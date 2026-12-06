package com.neademo.api.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** One turbine's hourly rollup. See {@link TurbineRollup}. */
@Entity
@Table(name = "turbine_hourly")
public class TurbineHourly extends TurbineRollup {

    protected TurbineHourly() {
    }
}
