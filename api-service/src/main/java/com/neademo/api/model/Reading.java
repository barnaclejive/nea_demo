package com.neademo.api.model;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Raw telemetry: one row per turbine per 5-minute reading. The source of truth. */
@Entity
@Table(name = "reading")
public class Reading extends Measurements {

    @EmbeddedId
    private ReadingId id;

    protected Reading() {
    }

    public ReadingId getId() { return id; }
}
