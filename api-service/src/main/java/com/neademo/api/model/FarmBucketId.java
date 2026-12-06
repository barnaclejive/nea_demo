package com.neademo.api.model;

import java.io.Serializable;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Key of a farm rollup row: the farm and the start (UTC) of the hour or day. */
@Embeddable
public record FarmBucketId(
        @Column(name = "farm_id", nullable = false) Integer farmId,
        @Column(name = "bucket_start", nullable = false) Instant bucketStart) implements Serializable {
}
