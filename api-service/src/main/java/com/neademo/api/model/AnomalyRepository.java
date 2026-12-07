package com.neademo.api.model;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnomalyRepository extends JpaRepository<Anomaly, Long> {

    /** Removes the events that start in a time window, so detection can be re-run over it. */
    @Modifying
    @Query("delete from Anomaly a where a.startedAt >= :from and a.startedAt < :to")
    int deleteStartedBetween(@Param("from") Instant from, @Param("to") Instant to);
}
