package com.neademo.api.dataload;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Minimal reader for the project's CSV files: a header line, comma-separated,
 * no quoting. Rows are streamed one at a time, so file size does not matter.
 */
final class CsvFile {

    private CsvFile() {
    }

    /** A data row; columns are looked up by header name. */
    record Row(Map<String, Integer> columns, String[] values, int lineNumber) {

        String get(String column) {
            return values[columns.get(column)];
        }
    }

    /** Calls the consumer for every data row. Fails if a required column is absent. */
    static void forEachRow(Path file, List<String> requiredColumns, Consumer<Row> consumer) {
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            String header = reader.readLine();
            if (header == null) {
                throw new IllegalArgumentException(file.getFileName() + " is empty");
            }
            Map<String, Integer> columns = new HashMap<>();
            String[] names = header.strip().split(",");
            for (int i = 0; i < names.length; i++) {
                columns.put(names[i].strip(), i);
            }
            for (String required : requiredColumns) {
                if (!columns.containsKey(required)) {
                    throw new IllegalArgumentException(
                            file.getFileName() + " is missing the column '" + required + "'");
                }
            }
            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (!line.isBlank()) {
                    consumer.accept(new Row(columns, line.split(",", -1), lineNumber));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + file, e);
        }
    }
}
