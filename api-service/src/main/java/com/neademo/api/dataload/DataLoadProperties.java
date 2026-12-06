package com.neademo.api.dataload;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where to load generated data from at startup (app.data-load.dir). Blank means do not load. */
@ConfigurationProperties("app.data-load")
public record DataLoadProperties(String dir) {

    public boolean enabled() {
        return dir != null && !dir.isBlank();
    }
}
