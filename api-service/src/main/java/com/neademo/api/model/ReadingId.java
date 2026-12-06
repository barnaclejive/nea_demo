package com.neademo.api.model;

import java.io.Serializable;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * A reading is identified by its turbine and the time it was measured. Turbine
 * first: MySQL stores rows in key order, so one turbine's readings sit together
 * in time order, which is how they are queried.
 */
@Embeddable
public record ReadingId(
        @Column(name = "turbine_id", nullable = false) Integer turbineId,
        @Column(name = "ts", nullable = false) Instant ts) implements Serializable {
}
