package com.neademo.api.status;

import java.time.Instant;

/** What the API reports about itself and its database. */
public record StatusResponse(String service, Instant time, String client, Database database) {

    public record Database(boolean connected, String product, String version) {

        static Database unavailable() {
            return new Database(false, null, null);
        }
    }
}
