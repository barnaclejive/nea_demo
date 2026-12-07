package com.neademo.api.dataload;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.EntityManager;

import com.neademo.api.model.TurbineRepository;

import org.springframework.stereotype.Component;

/**
 * Recalculates the rollup tables for a span of time from the raw readings.
 *
 * Buckets are always rebuilt from scratch and replaced, never adjusted, so the
 * result is the same whether readings arrived on time, late, out of order or
 * twice. Each statement is one set-based operation in the database (native SQL
 * through JPA): doing this row by row with entities would be far too slow.
 *
 * The reading table is only ever read by primary key range: the statement names
 * the turbines explicitly (turbine_id IN (...)) together with the time span, which
 * lets MySQL jump straight to each turbine's rows for that span. Joining from the
 * turbine table instead looks equivalent but makes MySQL read every reading a
 * turbine has ever had, so each load would be slower than the last.
 */
@Component
public class RollupCalculator {

    /** Minutes after measurement at which a reading counts as late: after the next one was measured. */
    public static final int LATE_AFTER_MINUTES = 7;

    private static final DateTimeFormatter SQL_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private static final String TURBINE_HOURLY = """
            REPLACE INTO turbine_hourly
                (turbine_id, bucket_start, expected_count, reading_count, late_count, power_sum_kw,
                 expected_power_sum_kw, rated_power_sum_kw, wind_sum_ms, rotor_sum_rpm, pitch_sum_deg,
                 pitch_max_deg, gearbox_temp_sum_c, gearbox_temp_max_c)
            SELECT r.turbine_id,
                   TIMESTAMPADD(HOUR, TIMESTAMPDIFF(HOUR, '2000-01-01', r.ts), '2000-01-01') AS bucket,
                   12, COUNT(*), SUM(TIMESTAMPDIFF(MINUTE, r.ts, r.received_at) >= %d), SUM(r.power_kw),
                   ROUND(SUM(%s), 1), SUM(t.rated_power_kw), SUM(r.wind_ms), SUM(r.rotor_rpm), SUM(r.pitch_deg),
                   MAX(r.pitch_deg), SUM(r.gearbox_temp_c), MAX(r.gearbox_temp_c)
            FROM reading r
            STRAIGHT_JOIN turbine t ON t.id = r.turbine_id
            WHERE r.turbine_id IN (%%s) AND r.ts >= ?1 AND r.ts < ?2
            GROUP BY r.turbine_id, bucket
            """.formatted(LATE_AFTER_MINUTES, PowerCurve.sql("r.wind_ms", "t.rated_power_kw"));

    private static final String TURBINE_DAILY = """
            REPLACE INTO turbine_daily
                (turbine_id, bucket_start, expected_count, reading_count, late_count, power_sum_kw,
                 expected_power_sum_kw, rated_power_sum_kw, wind_sum_ms, rotor_sum_rpm, pitch_sum_deg,
                 pitch_max_deg, gearbox_temp_sum_c, gearbox_temp_max_c)
            SELECT h.turbine_id, TIMESTAMP(DATE(h.bucket_start)) AS bucket,
                   288, SUM(h.reading_count), SUM(h.late_count), SUM(h.power_sum_kw),
                   SUM(h.expected_power_sum_kw), SUM(h.rated_power_sum_kw), SUM(h.wind_sum_ms), SUM(h.rotor_sum_rpm),
                   SUM(h.pitch_sum_deg), MAX(h.pitch_max_deg), SUM(h.gearbox_temp_sum_c), MAX(h.gearbox_temp_max_c)
            FROM turbine_hourly h
            WHERE h.bucket_start >= ?1 AND h.bucket_start < ?2
            GROUP BY h.turbine_id, bucket
            """;

    /** %1$s = turbine rollup table, %2$s = farm rollup table, %3$s = readings per turbine in a full bucket. */
    private static final String FARM_FROM_TURBINE = """
            REPLACE INTO %2$s
                (farm_id, bucket_start, turbine_count, reporting_count, expected_count, reading_count, late_count,
                 power_sum_kw, expected_power_sum_kw, rated_power_sum_kw, wind_sum_ms)
            SELECT t.farm_id, x.bucket_start, size.turbines, COUNT(*), size.turbines * %3$s,
                   SUM(x.reading_count), SUM(x.late_count), SUM(x.power_sum_kw), SUM(x.expected_power_sum_kw),
                   SUM(x.rated_power_sum_kw), SUM(x.wind_sum_ms)
            FROM %1$s x
            JOIN turbine t ON t.id = x.turbine_id
            JOIN (SELECT farm_id, COUNT(*) AS turbines FROM turbine GROUP BY farm_id) size ON size.farm_id = t.farm_id
            WHERE x.bucket_start >= ?1 AND x.bucket_start < ?2
            GROUP BY t.farm_id, x.bucket_start, size.turbines
            """;

    private static final String TURBINE_LATEST = """
            REPLACE INTO turbine_latest
                (turbine_id, ts, received_at, power_kw, wind_ms, rotor_rpm, pitch_deg, gearbox_temp_c)
            SELECT r.turbine_id, r.ts, r.received_at, r.power_kw, r.wind_ms, r.rotor_rpm, r.pitch_deg, r.gearbox_temp_c
            FROM reading r
            JOIN (SELECT turbine_id, MAX(ts) AS ts FROM reading GROUP BY turbine_id) newest
              ON newest.turbine_id = r.turbine_id AND newest.ts = r.ts
            """;

    private final EntityManager entityManager;
    private final TurbineRepository turbines;

    public RollupCalculator(EntityManager entityManager, TurbineRepository turbines) {
        this.entityManager = entityManager;
        this.turbines = turbines;
    }

    /** Rebuilds every rollup bucket that readings between the two times (inclusive) fall into. */
    public void recalculate(Instant firstReading, Instant lastReading) {
        Instant hourFrom = firstReading.truncatedTo(ChronoUnit.HOURS);
        Instant hourTo = lastReading.truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS);
        Instant dayFrom = firstReading.truncatedTo(ChronoUnit.DAYS);
        Instant dayTo = lastReading.truncatedTo(ChronoUnit.DAYS).plus(1, ChronoUnit.DAYS);

        // Order matters: daily is built from hourly, and farm from turbine.
        for (String turbineIds : IdChunks.of(turbines.findAllIds())) {
            run(TURBINE_HOURLY.formatted(turbineIds), hourFrom, hourTo);
        }
        run(TURBINE_DAILY, dayFrom, dayTo);
        run(FARM_FROM_TURBINE.formatted("turbine_hourly", "farm_hourly", 12), hourFrom, hourTo);
        run(FARM_FROM_TURBINE.formatted("turbine_daily", "farm_daily", 288), dayFrom, dayTo);
        entityManager.createNativeQuery(TURBINE_LATEST).executeUpdate();
    }

    private void run(String sql, Instant from, Instant to) {
        entityManager.createNativeQuery(sql)
                .setParameter(1, SQL_TIME.format(from))
                .setParameter(2, SQL_TIME.format(to))
                .executeUpdate();
    }
}
