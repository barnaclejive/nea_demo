package com.neademo.web.api;

import java.time.Instant;

/**
 * The API's answer to GET /api/v1/status, plus whether the API could be reached at all.
 */
public record ApiStatus(boolean reachable, String service, Instant time, String client, Database database) {

    public record Database(boolean connected, String product, String version) {
    }

    public static ApiStatus unreachable() {
        return new ApiStatus(false, null, null, null, new Database(false, null, null));
    }

    public boolean databaseConnected() {
        return database != null && database.connected();
    }
}
