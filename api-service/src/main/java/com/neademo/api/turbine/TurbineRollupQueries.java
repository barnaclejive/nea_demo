package com.neademo.api.turbine;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;

import com.neademo.api.common.Resolution;
import com.neademo.api.common.TimeRange;
import com.neademo.api.model.TurbineDaily;
import com.neademo.api.model.TurbineHourly;
import com.neademo.api.model.TurbineRollup;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the turbine rollup tables. Both queries name the turbines as well as the
 * time range, so the database reads only those turbines' rows through the
 * primary key (turbine, bucket start).
 */
@Component
@Transactional(readOnly = true)
public class TurbineRollupQueries {

    /** One turbine's sums over a range. */
    public record Totals(long readings, double powerSumKw, double ratedPowerSumKw) {
    }

    private final EntityManager entityManager;

    public TurbineRollupQueries(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** One turbine's buckets in the range, oldest first. */
    public List<? extends TurbineRollup> rows(Resolution resolution, int turbineId, TimeRange range) {
        Class<? extends TurbineRollup> table = table(resolution);
        return entityManager.createQuery("select r from " + table.getSimpleName() + " r"
                        + " where r.id.turbineId = :turbine and r.id.bucketStart >= :from and r.id.bucketStart < :to"
                        + " order by r.id.bucketStart", table)
                .setParameter("turbine", turbineId)
                .setParameter("from", range.from())
                .setParameter("to", range.to())
                .getResultList();
    }

    /** Sums over the range for each of the given turbines, by turbine id. Turbines with no data are absent. */
    public Map<Integer, Totals> totals(Resolution resolution, Collection<Integer> turbineIds, TimeRange range) {
        Map<Integer, Totals> totals = new HashMap<>();
        if (turbineIds.isEmpty()) {
            return totals;
        }
        List<Object[]> rows = entityManager.createQuery(
                        "select r.id.turbineId, sum(r.readingCount), sum(r.powerSumKw), sum(r.ratedPowerSumKw)"
                                + " from " + table(resolution).getSimpleName() + " r"
                                + " where r.id.turbineId in :turbines"
                                + " and r.id.bucketStart >= :from and r.id.bucketStart < :to"
                                + " group by r.id.turbineId", Object[].class)
                .setParameter("turbines", turbineIds)
                .setParameter("from", range.from())
                .setParameter("to", range.to())
                .getResultList();
        for (Object[] row : rows) {
            totals.put((Integer) row[0], new Totals(((Number) row[1]).longValue(),
                    ((Number) row[2]).doubleValue(), ((Number) row[3]).doubleValue()));
        }
        return totals;
    }

    private static Class<? extends TurbineRollup> table(Resolution resolution) {
        return resolution == Resolution.HOURLY ? TurbineHourly.class : TurbineDaily.class;
    }
}
