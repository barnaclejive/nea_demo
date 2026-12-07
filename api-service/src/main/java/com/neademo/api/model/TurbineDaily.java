package com.neademo.api.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** One turbine's daily rollup. See {@link TurbineRollup}. */
@Entity
@Table(name = "turbine_daily", indexes = @Index(name = "ix_turbine_daily_bucket", columnList = "bucket_start"))
public class TurbineDaily extends TurbineRollup {

    protected TurbineDaily() {
    }
}
