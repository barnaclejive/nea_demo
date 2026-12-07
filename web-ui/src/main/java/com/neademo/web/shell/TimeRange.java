package com.neademo.web.shell;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The global time range every page works in. Always UTC; {@code from} is inclusive and
 * {@code to} exclusive, as in the API. It lives in the URL, either as a preset
 * ({@code ?range=24h}) or as a custom range ({@code ?from=...&to=...}), so every view is
 * a shareable link.
 *
 * @param preset one of 6h, 24h, 7d, 30d, 6m, or "custom"
 * @param label  for people: "Last 24 hours" or "Custom range"
 */
public record TimeRange(Instant from, Instant to, String preset, String label) {

    public static final String DEFAULT_PRESET = "24h";
    public static final String CUSTOM = "custom";

    private static final Map<String, String> PRESET_LABELS = new LinkedHashMap<>();

    static {
        PRESET_LABELS.put("6h", "Last 6 hours");
        PRESET_LABELS.put("24h", "Last 24 hours");
        PRESET_LABELS.put("7d", "Last 7 days");
        PRESET_LABELS.put("30d", "Last 30 days");
        PRESET_LABELS.put("6m", "Last 6 months");
    }

    private static final Duration SLOT = Duration.ofMinutes(5);
    private static final DateTimeFormatter INPUT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("MMM d HH:mm", Locale.ENGLISH).withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DISPLAY_FORMAT_WITH_YEAR =
            DateTimeFormatter.ofPattern("MMM d yyyy HH:mm", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    /**
     * Works out the range from the request parameters. A valid {@code range} preset wins;
     * otherwise a valid {@code from}/{@code to} pair is a custom range; anything else
     * (missing, unparseable, or to not after from) is the default preset.
     *
     * Presets end at the end of the data, not at the wall clock, because the dataset is
     * historical: "last 24 hours" means the 24 hours up to the newest reading.
     *
     * @param dataThrough the newest reading in the fleet, or null if unknown (API down or
     *                    no data); the wall clock is used instead
     * @param now         the wall clock, passed in so tests can fix it
     */
    public static TimeRange resolve(String range, String from, String to, Instant dataThrough, Instant now) {
        if (!PRESET_LABELS.containsKey(range)) {
            Instant customFrom = parse(from);
            Instant customTo = parse(to);
            if (customFrom != null && customTo != null && customTo.isAfter(customFrom)) {
                return new TimeRange(customFrom, customTo, CUSTOM, "Custom range");
            }
            range = DEFAULT_PRESET;
        }
        Instant end = endOfSlot(dataThrough != null ? dataThrough : now);
        return new TimeRange(startOf(range, end), end, range, PRESET_LABELS.get(range));
    }

    /**
     * The end of the 5-minute slot the instant falls in. A reading stamped 20:25 gives
     * 20:30, so the exclusive end of the range still includes that reading.
     */
    private static Instant endOfSlot(Instant instant) {
        long slotSeconds = SLOT.toSeconds();
        long start = Math.floorDiv(instant.getEpochSecond(), slotSeconds) * slotSeconds;
        return Instant.ofEpochSecond(start).plus(SLOT);
    }

    private static Instant startOf(String preset, Instant end) {
        return switch (preset) {
            case "6h" -> end.minus(6, ChronoUnit.HOURS);
            case "7d" -> end.minus(7, ChronoUnit.DAYS);
            case "30d" -> end.minus(30, ChronoUnit.DAYS);
            case "6m" -> end.atOffset(ZoneOffset.UTC).minusMonths(6).toInstant();
            default -> end.minus(24, ChronoUnit.HOURS);
        };
    }

    /** Accepts an ISO instant (2026-12-06T20:30:00Z) or a datetime-local value (2026-12-06T20:30), read as UTC. */
    private static Instant parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(text.trim());
        } catch (DateTimeParseException notAnInstant) {
            try {
                return LocalDateTime.parse(text.trim()).toInstant(ZoneOffset.UTC);
            } catch (DateTimeParseException invalid) {
                return null;
            }
        }
    }

    public boolean custom() {
        return CUSTOM.equals(preset);
    }

    /** The preset names in display order, for the filter bar's buttons. */
    public List<String> presetNames() {
        return List.copyOf(PRESET_LABELS.keySet());
    }

    /**
     * The query-string fragment that carries this range to another page: "range=24h" or
     * "from=...&to=...". A preset stays a preset, so a bookmarked link keeps following the data.
     */
    public String query() {
        return custom() ? apiQuery() : "range=" + preset;
    }

    /** The resolved range as a query-string fragment for the API or /ui/data: "from=...&to=...". */
    public String apiQuery() {
        return "from=" + from + "&to=" + to;
    }

    /** The resolved range as parameters for {@code ApiClient.get}. The map is mutable: add page filters to it. */
    public Map<String, Object> apiParams() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("from", from);
        params.put("to", to);
        return params;
    }

    public Duration length() {
        return Duration.between(from, to);
    }

    /** "Dec 5 20:30 → Dec 6 20:30 UTC"; the year is added when the range is not within one year. */
    public String description() {
        boolean sameYear = from.atOffset(ZoneOffset.UTC).getYear() == to.atOffset(ZoneOffset.UTC).getYear();
        DateTimeFormatter format = sameYear ? DISPLAY_FORMAT : DISPLAY_FORMAT_WITH_YEAR;
        return format.format(from) + " → " + format.format(to) + " UTC";
    }

    /** For captions comparing with the range of equal length before this one: "vs previous 24h". */
    public String comparisonLabel() {
        return custom() ? "vs previous period" : "vs previous " + preset;
    }

    /** {@code from} as a value for an {@code <input type="datetime-local">}, in UTC. */
    public String fromInput() {
        return INPUT_FORMAT.format(from);
    }

    public String toInput() {
        return INPUT_FORMAT.format(to);
    }
}
