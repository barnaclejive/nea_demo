package com.neademo.api.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The most recent reading per turbine. Answers "what is every turbine doing now"
 * and "which turbines are late or silent" without touching the reading table.
 */
@Entity
@Table(name = "turbine_latest")
public class TurbineLatest extends Measurements {

    @Id
    @Column(name = "turbine_id")
    private Integer turbineId;

    @Column(nullable = false)
    private Instant ts;

    protected TurbineLatest() {
    }

    public Integer getTurbineId() { return turbineId; }
    public Instant getTs() { return ts; }
}
