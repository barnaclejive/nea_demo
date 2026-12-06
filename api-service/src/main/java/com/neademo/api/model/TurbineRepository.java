package com.neademo.api.model;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TurbineRepository extends JpaRepository<Turbine, Integer> {

    Optional<Turbine> findByCode(String code);

    long countByFarmCode(String farmCode);
}
