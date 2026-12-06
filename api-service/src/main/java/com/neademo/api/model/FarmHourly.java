package com.neademo.api.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** One farm's hourly rollup. See {@link FarmRollup}. */
@Entity
@Table(name = "farm_hourly", indexes = @Index(name = "ix_farm_hourly_bucket", columnList = "bucket_start"))
public class FarmHourly extends FarmRollup {

    protected FarmHourly() {
    }
}
