package com.neademo.api.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * One anomaly event: a run of consecutive anomalous readings on a turbine, found
 * when data is loaded. The unique constraint makes detection repeatable: running
 * it again over the same readings finds the same event instead of adding another.
 */
@Entity
@Table(name = "anomaly",
        uniqueConstraints = @UniqueConstraint(name = "uq_anomaly_event", columnNames = {"turbine_id", "type", "started_at"}),
        indexes = {
                @Index(name = "ix_anomaly_time", columnList = "started_at, id"),           // newest-first paging, fleet-wide
                @Index(name = "ix_anomaly_farm_time", columnList = "farm_id, started_at, id"),
                @Index(name = "ix_anomaly_ended", columnList = "ended_at")                 // "what is active now" for status
        })
public class Anomaly {

    public enum Severity { CRITICAL, WARNING }

    public enum Type {
        GEARBOX_OVERHEAT(Severity.CRITICAL),
        ZERO_OUTPUT_IN_WIND(Severity.CRITICAL),
        PITCH_SPIKE(Severity.WARNING);

        public final Severity severity;

        Type(Severity severity) {
            this.severity = severity;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "turbine_id", nullable = false)
    private Integer turbineId;

    /** Copied from the turbine so the table can be filtered by farm without a join. */
    @Column(name = "farm_id", nullable = false)
    private Integer farmId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Type type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Severity severity;

    /** The first and last anomalous readings. */
    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "ended_at", nullable = false)
    private Instant endedAt;

    @Column(name = "reading_count", nullable = false)
    private int readingCount;

    /** The worst value seen, e.g. the highest temperature. */
    @Column(name = "peak_value", nullable = false, precision = 8, scale = 1)
    private BigDecimal peakValue;

    /** Supporting value where one helps, e.g. the wind speed during zero output. */
    @Column(name = "context_value", precision = 8, scale = 1)
    private BigDecimal contextValue;

    protected Anomaly() {
    }

    public Anomaly(Integer turbineId, Integer farmId, Type type, Instant startedAt, Instant endedAt,
                   int readingCount, BigDecimal peakValue, BigDecimal contextValue) {
        this.turbineId = turbineId;
        this.farmId = farmId;
        this.type = type;
        this.severity = type.severity;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.readingCount = readingCount;
        this.peakValue = peakValue;
        this.contextValue = contextValue;
    }

    public Long getId() { return id; }
    public Integer getTurbineId() { return turbineId; }
    public Integer getFarmId() { return farmId; }
    public Type getType() { return type; }
    public Severity getSeverity() { return severity; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public int getReadingCount() { return readingCount; }
    public BigDecimal getPeakValue() { return peakValue; }
    public BigDecimal getContextValue() { return contextValue; }
}
