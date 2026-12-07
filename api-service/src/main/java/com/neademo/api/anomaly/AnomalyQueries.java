package com.neademo.api.anomaly;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import com.neademo.api.common.TimeRange;
import com.neademo.api.model.Anomaly;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every query on the anomaly table. Each one is shaped to use an index:
 * (started_at, id) fleet-wide, (farm_id, started_at, id) for one farm, and
 * (turbine_id, type, started_at) for one turbine.
 */
@Component
@Transactional(readOnly = true)
public class AnomalyQueries {

    private final EntityManager entityManager;

    public AnomalyQueries(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Events matching the filter, newest first, starting after the cursor (null for the first page). */
    public List<Anomaly> page(AnomalyFilter filter, AnomalyCursor cursor, int limit) {
        String jpql = "select a from Anomaly a where " + where(filter);
        if (cursor != null) {
            // The first condition is implied by the second, but lets the database seek straight to the cursor.
            jpql += " and a.startedAt <= :cursorTime and (a.startedAt < :cursorTime or a.id < :cursorId)";
        }
        TypedQuery<Anomaly> query = entityManager.createQuery(jpql + " order by a.startedAt desc, a.id desc",
                Anomaly.class);
        bind(query, filter);
        if (cursor != null) {
            query.setParameter("cursorTime", cursor.startedAt()).setParameter("cursorId", cursor.id());
        }
        return query.setMaxResults(limit).getResultList();
    }

    /** Event counts per type for the filter. */
    public Map<Anomaly.Type, Long> countByType(AnomalyFilter filter) {
        TypedQuery<Object[]> query = entityManager.createQuery(
                "select a.type, count(a) from Anomaly a where " + where(filter) + " group by a.type", Object[].class);
        bind(query, filter);
        Map<Anomaly.Type, Long> counts = new HashMap<>();
        for (Object[] row : query.getResultList()) {
            counts.put((Anomaly.Type) row[0], (Long) row[1]);
        }
        return counts;
    }

    /** Counts of the events that started in the range, by farm id. */
    public Map<Integer, AnomalyCounts> countsByFarm(TimeRange range) {
        return counts("a.farmId", AnomalyFilter.inRange(range));
    }

    /** Counts of one farm's events that started in the range, by turbine id. */
    public Map<Integer, AnomalyCounts> countsByTurbine(int farmId, TimeRange range) {
        return counts("a.turbineId", new AnomalyFilter(range, farmId, null, null, null));
    }

    private Map<Integer, AnomalyCounts> counts(String groupBy, AnomalyFilter filter) {
        TypedQuery<Object[]> query = entityManager.createQuery(
                "select " + groupBy + ", a.severity, count(a) from Anomaly a where " + where(filter)
                        + " group by " + groupBy + ", a.severity", Object[].class);
        bind(query, filter);
        Map<Integer, AnomalyCounts> counts = new HashMap<>();
        for (Object[] row : query.getResultList()) {
            long count = (Long) row[2];
            long critical = row[1] == Anomaly.Severity.CRITICAL ? count : 0;
            counts.merge((Integer) row[0], new AnomalyCounts(count, critical), AnomalyCounts::plus);
        }
        return counts;
    }

    /** One turbine's events that overlap the range (not only those that start in it), newest first. */
    public List<Anomaly> overlapping(int turbineId, TimeRange range, int limit) {
        return entityManager.createQuery("""
                        select a from Anomaly a
                        where a.turbineId = :turbine and a.startedAt < :to and a.endedAt >= :from
                        order by a.startedAt desc, a.id desc
                        """, Anomaly.class)
                .setParameter("turbine", turbineId)
                .setParameter("from", range.from())
                .setParameter("to", range.to())
                .setMaxResults(limit)
                .getResultList();
    }

    private static String where(AnomalyFilter filter) {
        List<String> conditions = new ArrayList<>(List.of("a.startedAt >= :from", "a.startedAt < :to"));
        if (filter.farmId() != null) {
            conditions.add("a.farmId = :farm");
        }
        if (filter.turbineId() != null) {
            conditions.add("a.turbineId = :turbine");
        }
        if (filter.type() != null) {
            conditions.add("a.type = :type");
        }
        if (filter.severity() != null) {
            conditions.add("a.severity = :severity");
        }
        return String.join(" and ", conditions);
    }

    private static void bind(TypedQuery<?> query, AnomalyFilter filter) {
        query.setParameter("from", filter.range().from()).setParameter("to", filter.range().to());
        if (filter.farmId() != null) {
            query.setParameter("farm", filter.farmId());
        }
        if (filter.turbineId() != null) {
            query.setParameter("turbine", filter.turbineId());
        }
        if (filter.type() != null) {
            query.setParameter("type", filter.type());
        }
        if (filter.severity() != null) {
            query.setParameter("severity", filter.severity());
        }
    }
}
