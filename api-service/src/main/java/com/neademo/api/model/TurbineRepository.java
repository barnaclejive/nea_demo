package com.neademo.api.model;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TurbineRepository extends JpaRepository<Turbine, Integer> {

    Optional<Turbine> findByCode(String code);

    long countByFarmCode(String farmCode);

    /** Every turbine with its farm loaded, sorted by code. Small: one row per turbine. */
    @Query("select t from Turbine t join fetch t.farm order by t.code")
    List<Turbine> findAllWithFarm();

    @Query("select t from Turbine t join fetch t.farm where t.code = :code")
    Optional<Turbine> findByCodeWithFarm(@Param("code") String code);

    @Query("select t.id from Turbine t order by t.id")
    List<Integer> findAllIds();
}
