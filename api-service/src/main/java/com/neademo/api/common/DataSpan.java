package com.neademo.api.common;

import java.time.Instant;

/**
 * The stretch of time the loaded data covers. {@code through} is the newest
 * reading in the fleet and is what the API treats as "now": the dataset is
 * historical, so the wall clock is never used. Both are null when nothing is loaded.
 */
public record DataSpan(Instant from, Instant through) {

    private static final long SLOT_SECONDS = Resolution.RAW.seconds();

    public boolean isEmpty() {
        return through == null;
    }

    /**
     * How many 5-minute readings one turbine owes between {@code start} (inclusive)
     * and {@code end} (exclusive). Slots before the data begins or after
     * {@code through} are not owed, so the hour or day still filling up is not
     * reported as incomplete.
     */
    public long dueSlots(Instant start, Instant end) {
        if (isEmpty()) {
            return 0;
        }
        long first = Math.max(slotIndex(start), slotIndex(from));
        long last = Math.min(slotIndex(end), slotIndex(through.plusSeconds(SLOT_SECONDS)));
        return Math.max(0, last - first);
    }

    /** Index of the first slot at or after the time. */
    private static long slotIndex(Instant time) {
        return Math.ceilDiv(time.getEpochSecond(), SLOT_SECONDS);
    }
}
