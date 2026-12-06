package com.neademo.api.status;

import java.security.Principal;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reports whether the API is up and can reach MySQL. It gives clients a simple
 * authenticated call to prove the whole chain works: client -> API -> database.
 */
@RestController
@RequestMapping("/api/v1/status")
public class StatusController {

    private static final Logger log = LoggerFactory.getLogger(StatusController.class);

    private final JdbcClient jdbc;
    private final String serviceName;

    public StatusController(JdbcClient jdbc, @Value("${spring.application.name}") String serviceName) {
        this.jdbc = jdbc;
        this.serviceName = serviceName;
    }

    @GetMapping
    public StatusResponse status(Principal client) {
        return new StatusResponse(serviceName, Instant.now(), client.getName(), checkDatabase());
    }

    private StatusResponse.Database checkDatabase() {
        try {
            String version = jdbc.sql("SELECT VERSION()").query(String.class).single();
            return new StatusResponse.Database(true, "MySQL", version);
        } catch (DataAccessException e) {
            log.warn("Database check failed: {}", e.getMostSpecificCause().getMessage());
            return StatusResponse.Database.unavailable();
        }
    }
}
