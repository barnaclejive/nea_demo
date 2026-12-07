package com.neademo.api.turbine;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.EntityManager;

import com.neademo.api.model.Reading;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place the API reads raw readings. Every query is for one turbine and
 * a bounded time range with a row limit, which the primary key (turbine, time)
 * answers directly: the rows wanted sit together, already in time order. The
 * table has no index on time alone, so a fleet-wide query must never be added here;
 * fleet questions belong to the rollup tables.
 */
@Component
@Transactional(readOnly = true)
public class ReadingQueries {

    private final EntityManager entityManager;

    public ReadingQueries(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Readings with {@code from <= ts < to}, oldest first. */
    public List<Reading> oldestFirst(int turbineId, Instant from, Instant to, int limit) {
        return query("asc", turbineId, from, to, limit);
    }

    /** Readings with {@code from <= ts < to}, newest first. */
    public List<Reading> newestFirst(int turbineId, Instant from, Instant to, int limit) {
        return query("desc", turbineId, from, to, limit);
    }

    private List<Reading> query(String order, int turbineId, Instant from, Instant to, int limit) {
        return entityManager.createQuery("select r from Reading r"
                        + " where r.id.turbineId = :turbine and r.id.ts >= :from and r.id.ts < :to"
                        + " order by r.id.ts " + order, Reading.class)
                .setParameter("turbine", turbineId)
                .setParameter("from", from)
                .setParameter("to", to)
                .setMaxResults(limit)
                .getResultList();
    }
}
