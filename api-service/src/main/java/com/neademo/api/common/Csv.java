package com.neademo.api.common;

import java.util.Arrays;
import java.util.stream.Collectors;

/** Minimal CSV writing: one line per call, values quoted only when they need it. */
public final class Csv {

    private Csv() {
    }

    public static String line(Object... values) {
        return Arrays.stream(values).map(Csv::field).collect(Collectors.joining(",")) + "\n";
    }

    private static String field(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }
}
