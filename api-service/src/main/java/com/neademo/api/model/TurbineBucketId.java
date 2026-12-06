package com.neademo.api.model;

import java.io.Serializable;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Key of a turbine rollup row: the turbine and the start (UTC) of the hour or day. */
@Embeddable
public record TurbineBucketId(
        @Column(name = "turbine_id", nullable = false) Integer turbineId,
        @Column(name = "bucket_start", nullable = false) Instant bucketStart) implements Serializable {
}
