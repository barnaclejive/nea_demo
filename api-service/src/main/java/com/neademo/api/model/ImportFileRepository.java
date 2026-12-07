package com.neademo.api.model;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportFileRepository extends JpaRepository<ImportFile, Long> {

    Optional<ImportFile> findByFileName(String fileName);
}
