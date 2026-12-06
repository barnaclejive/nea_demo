package com.neademo.api.model;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmRepository extends JpaRepository<Farm, Integer> {

    Optional<Farm> findByCode(String code);
}
