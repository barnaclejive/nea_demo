package com.neademo.api.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** One turbine's daily rollup. See {@link TurbineRollup}. */
@Entity
@Table(name = "turbine_daily")
public class TurbineDaily extends TurbineRollup {

    protected TurbineDaily() {
    }
}
