package com.neademo.api.fleet;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import com.neademo.api.anomaly.AnomalyCounts;
import com.neademo.api.anomaly.AnomalyQueries;
import com.neademo.api.common.DataSpan;
import com.neademo.api.common.Resolution;
import com.neademo.api.common.TimeRange;
import com.neademo.api.model.FarmDaily;
import com.neademo.api.model.FarmHourly;
import com.neademo.api.model.FarmRollup;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fleet and farm figures, all read from the farm rollup tables: farm_hourly for
 * ranges up to 14 days, farm_daily beyond. The rows are few (farms x buckets,
 * a few thousand at most), so they are fetched and added up here in Java. The
 * cost does not depend on the number of turbines or readings.
 */
@Service
@Transactional(readOnly = true)
public class FarmRollupService {

    /** One farm's figures: the selected range, plus the previous range's capacity factor for comparison. */
    public record FarmFigures(Period current, Double previousCapacityFactor) {
    }

    /** Totals for a range and for the range of equal length just before it. */
    private static final class TwoPeriods {
        final RollupTotals current = new RollupTotals();
        final RollupTotals previous = new RollupTotals();
    }

    private final EntityManager entityManager;
    private final AnomalyQueries anomalies;

    public FarmRollupService(EntityManager entityManager, AnomalyQueries anomalies) {
        this.entityManager = entityManager;
        this.anomalies = anomalies;
    }

    /** The whole fleet's figures for the range and for the range before it. */
    public Periods fleetPeriods(TimeRange requested, DataSpan span) {
        Resolution resolution = Resolution.forFarms(requested);
        TimeRange range = resolution.widen(requested);

        // Farms are combined by adding their sums and counts, never by averaging their ratios.
        TwoPeriods fleet = new TwoPeriods();
        for (TwoPeriods farm : totalsByFarm(resolution, range, span).values()) {
            fleet.current.add(farm.current);
            fleet.previous.add(farm.previous);
        }
        return new Periods(range, resolution,
                fleet.current.toPeriod(sum(anomalies.countsByFarm(range).values())),
                fleet.previous.toPeriod(sum(anomalies.countsByFarm(range.previous()).values())));
    }

    /** Figures for each of the given farms, by farm id. A farm with no data gets nulls, not zeros. */
    public Map<Integer, FarmFigures> farmFigures(TimeRange requested, DataSpan span, Collection<Integer> farmIds) {
        Resolution resolution = Resolution.forFarms(requested);
        TimeRange range = resolution.widen(requested);
        Map<Integer, TwoPeriods> totals = totalsByFarm(resolution, range, span);
        Map<Integer, AnomalyCounts> anomalyCounts = anomalies.countsByFarm(range);

        Map<Integer, FarmFigures> figures = new HashMap<>();
        for (Integer farmId : farmIds) {
            TwoPeriods farm = totals.getOrDefault(farmId, new TwoPeriods());
            Period current = farm.current.toPeriod(anomalyCounts.getOrDefault(farmId, AnomalyCounts.NONE));
            figures.put(farmId, new FarmFigures(current, farm.previous.capacityFactor()));
        }
        return figures;
    }

    /**
     * The trend for the fleet ({@code farmId} null) or one farm. If the range holds
     * more buckets than {@code maxPoints}, neighbouring buckets are merged.
     */
    public Series series(TimeRange requested, int maxPoints, Integer farmId, DataSpan span) {
        Resolution resolution = Resolution.forFarms(requested);
        TimeRange range = resolution.widen(requested);
        long merge = Math.ceilDiv(resolution.bucketsIn(range), maxPoints);
        long pointSeconds = resolution.seconds() * merge;

        // Rows of every farm that fall in the same point are added together.
        Map<Instant, RollupTotals> totalsByPoint = new TreeMap<>();
        for (FarmRollup row : rows(resolution, range, farmId)) {
            Instant bucket = row.getId().bucketStart();
            long pointIndex = (bucket.getEpochSecond() - range.from().getEpochSecond()) / pointSeconds;
            Instant pointStart = range.from().plusSeconds(pointIndex * pointSeconds);
            totalsByPoint.computeIfAbsent(pointStart, start -> new RollupTotals())
                    .add(row, span.dueSlots(bucket, bucket.plusSeconds(resolution.seconds())));
        }

        List<Series.Point> points = new ArrayList<>();
        totalsByPoint.forEach((start, totals) -> {
            // Average over the 5-minute slots in the point, leaving out slots the data has not reached yet.
            long slots = span.dueSlots(start, start.plusSeconds(pointSeconds));
            points.add(new Series.Point(start, totals.avgPowerKw(slots), totals.avgExpectedPowerKw(slots),
                    totals.capacityFactor(), totals.completeness(), totals.avgWindMs()));
        });
        return new Series(resolution, pointSeconds, points);
    }

    /** One read covers both periods; each row goes to the period its bucket falls in. */
    private Map<Integer, TwoPeriods> totalsByFarm(Resolution resolution, TimeRange range, DataSpan span) {
        TimeRange both = new TimeRange(range.previous().from(), range.to());
        Map<Integer, TwoPeriods> totals = new HashMap<>();
        for (FarmRollup row : rows(resolution, both, null)) {
            Instant bucket = row.getId().bucketStart();
            TwoPeriods farm = totals.computeIfAbsent(row.getId().farmId(), id -> new TwoPeriods());
            (range.contains(bucket) ? farm.current : farm.previous)
                    .add(row, span.dueSlots(bucket, bucket.plusSeconds(resolution.seconds())));
        }
        return totals;
    }

    /** Rollup rows whose bucket starts in the range, for one farm or (null) all farms. */
    private List<? extends FarmRollup> rows(Resolution resolution, TimeRange range, Integer farmId) {
        Class<? extends FarmRollup> table = resolution == Resolution.HOURLY
                ? FarmHourly.class : FarmDaily.class;
        String jpql = "select r from " + table.getSimpleName() + " r"
                + " where r.id.bucketStart >= :from and r.id.bucketStart < :to"
                + (farmId == null ? "" : " and r.id.farmId = :farm");
        TypedQuery<? extends FarmRollup> query = entityManager.createQuery(jpql, table)
                .setParameter("from", range.from())
                .setParameter("to", range.to());
        if (farmId != null) {
            query.setParameter("farm", farmId);
        }
        return query.getResultList();
    }

    private static AnomalyCounts sum(Collection<AnomalyCounts> counts) {
        return counts.stream().reduce(AnomalyCounts.NONE, AnomalyCounts::plus);
    }
}
