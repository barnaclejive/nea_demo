package com.neademo.api.turbine;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.neademo.api.anomaly.AnomalyQueries;
import com.neademo.api.anomaly.AnomalyService;
import com.neademo.api.common.Csv;
import com.neademo.api.common.DataSpan;
import com.neademo.api.common.FleetState;
import com.neademo.api.common.FleetStateReader;
import com.neademo.api.common.NotFoundException;
import com.neademo.api.common.Numbers;
import com.neademo.api.common.Resolution;
import com.neademo.api.common.TimeRange;
import com.neademo.api.dataload.PowerCurve;
import com.neademo.api.dataload.RollupCalculator;
import com.neademo.api.model.Anomaly;
import com.neademo.api.model.Reading;
import com.neademo.api.model.Turbine;
import com.neademo.api.model.TurbineRepository;

import org.springframework.stereotype.Service;

/** One turbine's detail, chart data and raw readings. */
@Service
public class TurbineService {

    /** Most anomaly events returned with a chart. */
    private static final int MAX_SERIES_ANOMALIES = 500;

    /** Rows fetched per query while exporting, so memory use does not grow with the export. */
    private static final int CSV_PAGE = 2000;

    /** The precision of the stored timestamps: the smallest step to "just after" a reading. */
    private static final Duration TIME_PRECISION = Duration.of(1, ChronoUnit.MICROS);

    private final TurbineRepository turbines;
    private final FleetStateReader fleetState;
    private final ReadingQueries readings;
    private final TurbineRollupQueries rollups;
    private final AnomalyQueries anomalyQueries;
    private final AnomalyService anomalies;

    public TurbineService(TurbineRepository turbines, FleetStateReader fleetState, ReadingQueries readings,
                          TurbineRollupQueries rollups, AnomalyQueries anomalyQueries, AnomalyService anomalies) {
        this.turbines = turbines;
        this.fleetState = fleetState;
        this.readings = readings;
        this.rollups = rollups;
        this.anomalyQueries = anomalyQueries;
        this.anomalies = anomalies;
    }

    /** The turbine with its farm, or a 404. */
    public Turbine find(String code) {
        return turbines.findByCodeWithFarm(code)
                .orElseThrow(() -> new NotFoundException("No turbine with code " + code));
    }

    public TurbineDetail detail(String code) {
        Turbine turbine = find(code);
        FleetState state = fleetState.read();
        return new TurbineDetail(turbine.getCode(), turbine.getFarm().getCode(), turbine.getFarm().getName(),
                turbine.getLatitude(), turbine.getLongitude(), turbine.getRatedPowerKw(),
                state.status(turbine), state.latest(turbine));
    }

    /**
     * Chart data at the finest resolution that fits in {@code maxPoints}: raw
     * readings for short ranges, hourly or daily rollups for longer ones.
     */
    public TurbineSeries series(String code, TimeRange requested, int maxPoints) {
        Turbine turbine = find(code);
        DataSpan span = fleetState.dataSpan();
        Resolution resolution = Resolution.forTurbine(requested, maxPoints);
        // Aligning to whole buckets is what lets a missing bucket be recognised.
        TimeRange range = resolution.widen(requested);

        List<TurbineSeries.Point> points = resolution == Resolution.RAW
                ? rawPoints(turbine, range)
                : rollupPoints(turbine, resolution, range, span);

        // Nothing after the end of the data is "missing": it has not happened yet.
        List<TurbineSeries.Gap> gaps = List.of();
        if (!span.isEmpty()) {
            Instant gapsEnd = range.to().isBefore(span.through()) ? range.to() : span.through();
            Set<Instant> present = points.stream().map(TurbineSeries.Point::t).collect(Collectors.toSet());
            gaps = TurbineSeries.findGaps(present, range.from(), gapsEnd, resolution.seconds());
        }

        List<Anomaly> events = anomalyQueries.overlapping(turbine.getId(), requested, MAX_SERIES_ANOMALIES);
        return new TurbineSeries(resolution, resolution.seconds(), points, gaps, anomalies.views(events));
    }

    private List<TurbineSeries.Point> rawPoints(Turbine turbine, TimeRange range) {
        int slots = (int) Resolution.RAW.bucketsIn(range);
        return readings.oldestFirst(turbine.getId(), range.from(), range.to(), slots).stream()
                .map(reading -> new TurbineSeries.Point(reading.getId().ts(),
                        reading.getPowerKw().doubleValue(), expectedKw(reading, turbine),
                        reading.getWindMs().doubleValue(), reading.getRotorRpm().doubleValue(),
                        reading.getPitchDeg().doubleValue(), reading.getPitchDeg().doubleValue(),
                        reading.getGearboxTempC().doubleValue(), reading.getGearboxTempC().doubleValue(),
                        1, 1))
                .toList();
    }

    private List<TurbineSeries.Point> rollupPoints(Turbine turbine, Resolution resolution, TimeRange range,
                                                   DataSpan span) {
        return rollups.rows(resolution, turbine.getId(), range).stream().map(row -> {
            Instant bucket = row.getId().bucketStart();
            int count = row.getReadingCount();
            return new TurbineSeries.Point(bucket,
                    average(row.getPowerSumKw(), count), average(row.getExpectedPowerSumKw(), count),
                    average(row.getWindSumMs(), count), average(row.getRotorSumRpm(), count),
                    average(row.getPitchSumDeg(), count), row.getPitchMaxDeg().doubleValue(),
                    average(row.getGearboxTempSumC(), count), row.getGearboxTempMaxC().doubleValue(),
                    count, span.dueSlots(bucket, bucket.plusSeconds(resolution.seconds())));
        }).toList();
    }

    private static Double average(BigDecimal sum, int count) {
        return Numbers.average(sum.doubleValue(), count);
    }

    /**
     * Raw readings, newest first. The cursor is the time of the last reading
     * returned: the next page is "readings before that time". Unlike a page
     * number this never skips or repeats a row, and costs the same on every page.
     */
    public ReadingPage readings(String code, TimeRange range, Instant before, int limit) {
        Turbine turbine = find(code);
        Instant upTo = before != null && before.isBefore(range.to()) ? before : range.to();
        // One extra row tells us whether there is a next page without a second query.
        List<Reading> found = readings.newestFirst(turbine.getId(), range.from(), upTo, limit + 1);
        boolean more = found.size() > limit;
        List<Reading> page = more ? found.subList(0, limit) : found;
        String nextCursor = more ? page.getLast().getId().ts().toString() : null;
        return new ReadingPage(rows(turbine, page), nextCursor);
    }

    /** Writes every reading in the range, oldest first, fetching a bounded page at a time. */
    public void writeReadingsCsv(Turbine turbine, TimeRange range, Writer out) throws IOException {
        out.write(Csv.line("turbine", "ts", "received_at", "delay_minutes", "late", "power_kw", "expected_power_kw",
                "wind_ms", "rotor_rpm", "pitch_deg", "gearbox_temp_c", "anomaly_types"));
        Instant from = range.from();
        while (true) {
            List<Reading> page = readings.oldestFirst(turbine.getId(), from, range.to(), CSV_PAGE);
            for (ReadingPage.Row row : rows(turbine, page)) {
                String types = row.anomalyTypes().stream().map(Enum::name).collect(Collectors.joining("|"));
                out.write(Csv.line(turbine.getCode(), row.ts(), row.receivedAt(), row.delayMinutes(), row.late(),
                        row.powerKw(), row.expectedPowerKw(), row.windMs(), row.rotorRpm(), row.pitchDeg(),
                        row.gearboxTempC(), types));
            }
            out.flush();
            if (page.size() < CSV_PAGE) {
                return;
            }
            from = page.getLast().getId().ts().plus(TIME_PRECISION);
        }
    }

    /** Adds what is derived per reading: delay, lateness, expected power and the events it falls inside. */
    private List<ReadingPage.Row> rows(Turbine turbine, List<Reading> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        // The page is in time order (either direction), so its ends are its first and last rows.
        Instant first = page.getFirst().getId().ts();
        Instant last = page.getLast().getId().ts();
        TimeRange covered = first.isBefore(last)
                ? new TimeRange(first, last.plus(TIME_PRECISION))
                : new TimeRange(last, first.plus(TIME_PRECISION));
        List<Anomaly> events = anomalyQueries.overlapping(turbine.getId(), covered, Integer.MAX_VALUE);

        return page.stream().map(reading -> {
            Instant ts = reading.getId().ts();
            long delayMinutes = Duration.between(ts, reading.getReceivedAt()).toMinutes();
            List<Anomaly.Type> types = events.stream()
                    .filter(event -> !ts.isBefore(event.getStartedAt()) && !ts.isAfter(event.getEndedAt()))
                    .map(Anomaly::getType).distinct().sorted().toList();
            return new ReadingPage.Row(ts, reading.getReceivedAt(), delayMinutes,
                    delayMinutes >= RollupCalculator.LATE_AFTER_MINUTES,
                    reading.getPowerKw(), expectedKw(reading, turbine), reading.getWindMs(), reading.getRotorRpm(),
                    reading.getPitchDeg(), reading.getGearboxTempC(), types);
        }).toList();
    }

    /** What the power curve predicts for the wind this reading measured. */
    private static double expectedKw(Reading reading, Turbine turbine) {
        return Numbers.round(PowerCurve.expectedKw(reading.getWindMs().doubleValue(),
                turbine.getRatedPowerKw().doubleValue()), 1);
    }
}
