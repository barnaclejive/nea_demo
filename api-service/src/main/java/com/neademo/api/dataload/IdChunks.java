package com.neademo.api.dataload;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Splits a list of numeric ids into comma-separated groups for SQL IN (...) lists,
 * so a statement stays a manageable size however large the fleet grows.
 */
final class IdChunks {

    private static final int SIZE = 500;

    private IdChunks() {
    }

    static List<String> of(List<Integer> ids) {
        List<String> chunks = new ArrayList<>();
        for (int start = 0; start < ids.size(); start += SIZE) {
            chunks.add(ids.subList(start, Math.min(ids.size(), start + SIZE)).stream()
                    .map(String::valueOf).collect(Collectors.joining(",")));
        }
        return chunks;
    }
}
