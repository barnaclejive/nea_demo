package com.neademo.api.status;

import java.security.Principal;
import java.time.Instant;

import jakarta.persistence.EntityManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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

    private final EntityManager entityManager;
    private final String serviceName;

    public StatusController(EntityManager entityManager, @Value("${spring.application.name}") String serviceName) {
        this.entityManager = entityManager;
        this.serviceName = serviceName;
    }

    @GetMapping
    public StatusResponse status(Principal client) {
        return new StatusResponse(serviceName, Instant.now(), client.getName(), checkDatabase());
    }

    private StatusResponse.Database checkDatabase() {
        try {
            String version = (String) entityManager.createNativeQuery("SELECT VERSION()").getSingleResult();
            return new StatusResponse.Database(true, "MySQL", version);
        } catch (RuntimeException e) {
            log.warn("Database check failed: {}", e.getMessage());
            return StatusResponse.Database.unavailable();
        }
    }
}
