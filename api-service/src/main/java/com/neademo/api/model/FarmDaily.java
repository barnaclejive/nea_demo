package com.neademo.api.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** One farm's daily rollup. See {@link FarmRollup}. */
@Entity
@Table(name = "farm_daily", indexes = @Index(name = "ix_farm_daily_bucket", columnList = "bucket_start"))
public class FarmDaily extends FarmRollup {

    protected FarmDaily() {
    }
}
