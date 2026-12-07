package com.neademo.api.common;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;

import com.neademo.api.model.Anomaly;
import com.neademo.api.model.Farm;
import com.neademo.api.model.FarmRepository;
import com.neademo.api.model.Turbine;
import com.neademo.api.model.TurbineLatest;
import com.neademo.api.model.TurbineRepository;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the {@link FleetState} and the {@link DataSpan}. Everything here comes
 * from small tables (one row per farm or turbine, plus the last hour's
 * anomalies), so the cost does not depend on how much telemetry is stored.
 */
@Component
@Transactional(readOnly = true)
public class FleetStateReader {

    private final EntityManager entityManager;
    private final FarmRepository farms;
    private final TurbineRepository turbines;

    public FleetStateReader(EntityManager entityManager, FarmRepository farms, TurbineRepository turbines) {
        this.entityManager = entityManager;
        this.farms = farms;
        this.turbines = turbines;
    }

    /**
     * The data runs from the oldest reading to the newest. The newest comes from
     * turbine_latest. The oldest is the one fleet-wide question asked of the reading
     * table, and it is cheap: MySQL reads only the first key entry per turbine
     * (EXPLAIN shows "Using index for group-by"), never the readings themselves.
     */
    public DataSpan dataSpan() {
        Instant through = entityManager.createQuery("select max(l.ts) from TurbineLatest l", Instant.class)
                .getSingleResult();
        Instant from = (Instant) entityManager.createNativeQuery(
                "SELECT MIN(first_ts) FROM (SELECT MIN(ts) AS first_ts FROM reading GROUP BY turbine_id) firsts",
                Instant.class).getSingleResult();
        return new DataSpan(from, through);
    }

    public FleetState read() {
        DataSpan span = dataSpan();
        List<Farm> allFarms = farms.findAll(Sort.by("code"));
        List<Turbine> allTurbines = turbines.findAllWithFarm();
        Map<Integer, TurbineLatest> latest = entityManager
                .createQuery("select l from TurbineLatest l", TurbineLatest.class).getResultStream()
                .collect(Collectors.toMap(TurbineLatest::getTurbineId, Function.identity()));

        Set<Integer> critical = new HashSet<>();
        Set<Integer> warning = new HashSet<>();
        if (!span.isEmpty()) {
            // Events that overlap the last hour: not yet over when it began, and started before it ended.
            List<Anomaly> active = entityManager.createQuery(
                            "select a from Anomaly a where a.endedAt >= :windowStart and a.startedAt <= :through",
                            Anomaly.class)
                    .setParameter("windowStart", span.through().minus(FleetState.STATUS_WINDOW))
                    .setParameter("through", span.through())
                    .getResultList();
            for (Anomaly anomaly : active) {
                (anomaly.getSeverity() == Anomaly.Severity.CRITICAL ? critical : warning).add(anomaly.getTurbineId());
            }
        }
        return new FleetState(span, allFarms, allTurbines, latest, critical, warning);
    }
}
