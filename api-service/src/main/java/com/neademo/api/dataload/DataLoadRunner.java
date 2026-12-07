package com.neademo.api.dataload;

import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Loads a generated data folder at startup when app.data-load.dir is set, then
 * leaves the API running. The API answers requests while the load is in
 * progress. Files already loaded are skipped, so an interrupted load resumes. This is the demo's way of getting data into MySQL;
 * uploading through the website was left out to save time.
 */
@Component
public class DataLoadRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataLoadRunner.class);

    private final DataLoadProperties properties;
    private final ReferenceDataLoader referenceData;
    private final TelemetryLoader telemetry;

    public DataLoadRunner(DataLoadProperties properties, ReferenceDataLoader referenceData, TelemetryLoader telemetry) {
        this.properties = properties;
        this.referenceData = referenceData;
        this.telemetry = telemetry;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }
        Path dir = Path.of(properties.dir()).toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            throw new IllegalArgumentException("app.data-load.dir is not a folder: " + dir);
        }
        log.info("Loading data from {}", dir);
        referenceData.load(dir);
        Path telemetryDir = dir.resolve("telemetry");
        if (Files.isDirectory(telemetryDir)) {
            telemetry.loadDirectory(telemetryDir);
        } else {
            log.warn("No telemetry folder in {}; only farms and turbines were loaded", dir);
        }
    }
}
