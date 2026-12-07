package com.neademo.api.anomaly;

import java.io.IOException;
import java.io.Writer;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.neademo.api.common.Csv;
import com.neademo.api.common.NotFoundException;
import com.neademo.api.common.TimeRange;
import com.neademo.api.model.Anomaly;
import com.neademo.api.model.FarmRepository;
import com.neademo.api.model.Turbine;
import com.neademo.api.model.TurbineRepository;

import org.springframework.stereotype.Service;

/** The anomaly list, its summary and its CSV export. */
@Service
public class AnomalyService {

    /** Rows fetched per query while exporting, so memory use does not grow with the export. */
    private static final int CSV_PAGE = 500;

    private final AnomalyQueries queries;
    private final FarmRepository farms;
    private final TurbineRepository turbines;

    public AnomalyService(AnomalyQueries queries, FarmRepository farms, TurbineRepository turbines) {
        this.queries = queries;
        this.farms = farms;
        this.turbines = turbines;
    }

    /** Builds the filter, translating the farm and turbine codes to ids. An unknown code is a 404. */
    public AnomalyFilter filter(TimeRange range, String farmCode, String turbineCode,
                                Anomaly.Type type, Anomaly.Severity severity) {
        Integer farmId = farmCode == null ? null : farms.findByCode(farmCode)
                .orElseThrow(() -> new NotFoundException("No farm with code " + farmCode)).getId();
        Integer turbineId = turbineCode == null ? null : turbines.findByCode(turbineCode)
                .orElseThrow(() -> new NotFoundException("No turbine with code " + turbineCode)).getId();
        return new AnomalyFilter(range, farmId, turbineId, type, severity);
    }

    public AnomalyPage page(AnomalyFilter filter, AnomalyCursor cursor, int limit) {
        // One extra row tells us whether there is a next page without a second query.
        List<Anomaly> found = queries.page(filter, cursor, limit + 1);
        boolean more = found.size() > limit;
        List<Anomaly> page = more ? found.subList(0, limit) : found;
        String nextCursor = more ? AnomalyCursor.after(page.getLast()).text() : null;
        return new AnomalyPage(views(page), nextCursor);
    }

    public AnomalySummary summary(AnomalyFilter filter) {
        Map<Anomaly.Type, Long> found = queries.countByType(filter);
        Map<Anomaly.Type, Long> byType = new EnumMap<>(Anomaly.Type.class);
        Map<Anomaly.Severity, Long> bySeverity = new EnumMap<>(Anomaly.Severity.class);
        for (Anomaly.Severity severity : Anomaly.Severity.values()) {
            bySeverity.put(severity, 0L);
        }
        long total = 0;
        for (Anomaly.Type type : Anomaly.Type.values()) {
            long count = found.getOrDefault(type, 0L);
            byType.put(type, count);
            bySeverity.merge(type.severity, count, Long::sum);   // severity follows from the type
            total += count;
        }
        return new AnomalySummary(total, bySeverity, byType);
    }

    /** Writes every matching event, newest first, reading the table a page at a time. */
    public void writeCsv(AnomalyFilter filter, Writer out) throws IOException {
        out.write(Csv.line("id", "turbine", "farm", "farm_name", "type", "severity", "started_at", "ended_at",
                "duration_minutes", "reading_count", "peak_value", "peak_unit", "context_value", "description"));
        Map<Integer, Turbine> turbinesById = turbinesById();
        AnomalyCursor cursor = null;
        while (true) {
            List<Anomaly> page = queries.page(filter, cursor, CSV_PAGE);
            for (Anomaly anomaly : page) {
                AnomalyView a = AnomalyView.of(anomaly, turbinesById.get(anomaly.getTurbineId()));
                out.write(Csv.line(a.id(), a.turbineCode(), a.farmCode(), a.farmName(), a.type(), a.severity(),
                        a.startedAt(), a.endedAt(), a.durationMinutes(), a.readingCount(), a.peakValue(),
                        a.peakUnit(), a.contextValue(), a.description()));
            }
            out.flush();
            if (page.size() < CSV_PAGE) {
                return;
            }
            cursor = AnomalyCursor.after(page.getLast());
        }
    }

    /** Adds turbine and farm codes. The turbine table is small, so it is read whole instead of joined. */
    public List<AnomalyView> views(List<Anomaly> anomalies) {
        if (anomalies.isEmpty()) {
            return List.of();
        }
        Map<Integer, Turbine> turbinesById = turbinesById();
        return anomalies.stream()
                .map(anomaly -> AnomalyView.of(anomaly, turbinesById.get(anomaly.getTurbineId())))
                .toList();
    }

    private Map<Integer, Turbine> turbinesById() {
        return turbines.findAllWithFarm().stream().collect(Collectors.toMap(Turbine::getId, Function.identity()));
    }
}
