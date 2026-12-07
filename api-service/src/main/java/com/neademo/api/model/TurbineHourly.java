package com.neademo.api.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** One turbine's hourly rollup. See {@link TurbineRollup}. */
@Entity
@Table(name = "turbine_hourly", indexes = @Index(name = "ix_turbine_hourly_bucket", columnList = "bucket_start"))
public class TurbineHourly extends TurbineRollup {

    protected TurbineHourly() {
    }
}
