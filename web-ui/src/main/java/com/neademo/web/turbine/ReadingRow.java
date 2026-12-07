package com.neademo.web.turbine;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.neademo.web.anomaly.AnomalyType;
import com.neademo.web.turbine.TurbineApi.Reading;

/**
 * A row of the readings table: a reading, plus how many 5-minute readings are missing
 * between it and the newer reading shown above it. The table shows that gap as a row of
 * its own ("No reading received"), so missing data is as visible as data.
 *
 * turbine.js does the same for the pages it appends ("Load older").
 *
 * @param missingAbove     number of missing readings directly above this one; 0 if none
 * @param newestMissingTs  the time of the newest of them, or null
 */
public record ReadingRow(Reading reading, int missingAbove, Instant newestMissingTs) {

    /** The names of the anomalies this reading is part of: "Gearbox overheating". */
    public List<String> anomalyLabels() {
        return reading.anomalyTypes() == null ? List.of()
                : reading.anomalyTypes().stream().map(AnomalyType::labelOf).toList();
    }

    private static final Duration SLOT = Duration.ofMinutes(5);

    /** Readings must be newest first, as the API returns them. */
    public static List<ReadingRow> of(List<Reading> readings) {
        List<ReadingRow> rows = new ArrayList<>();
        Instant newer = null;
        for (Reading reading : readings) {
            int missing = newer == null ? 0 : (int) (Duration.between(reading.ts(), newer).dividedBy(SLOT) - 1);
            rows.add(new ReadingRow(reading, Math.max(missing, 0), missing > 0 ? newer.minus(SLOT) : null));
            newer = reading.ts();
        }
        return rows;
    }
}
