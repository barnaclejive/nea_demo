package com.neademo.api.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One telemetry file that was loaded. Lets an interrupted load resume (finished
 * files are skipped) and records what each file contributed.
 */
@Entity
@Table(name = "import_file")
public class ImportFile {

    public enum Status { LOADING, LOADED, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "file_name", nullable = false, unique = true)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Column(name = "rows_read", nullable = false)
    private int rowsRead;

    @Column(name = "rows_loaded", nullable = false)
    private int rowsLoaded;

    @Column(name = "rows_duplicate", nullable = false)
    private int rowsDuplicate;

    @Column(name = "rows_late", nullable = false)
    private int rowsLate;

    @Column(name = "rows_rejected", nullable = false)
    private int rowsRejected;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(length = 1000)
    private String error;

    protected ImportFile() {
    }

    public ImportFile(String fileName) {
        this.fileName = fileName;
    }

    public void started(Instant when) {
        status = Status.LOADING;
        startedAt = when;
        finishedAt = null;
        error = null;
        rowsRead = rowsLoaded = rowsDuplicate = rowsLate = rowsRejected = 0;
    }

    public void loaded(Instant when, int read, int loaded, int duplicate, int late, int rejected) {
        status = Status.LOADED;
        finishedAt = when;
        rowsRead = read;
        rowsLoaded = loaded;
        rowsDuplicate = duplicate;
        rowsLate = late;
        rowsRejected = rejected;
    }

    public void failed(Instant when, String message) {
        status = Status.FAILED;
        finishedAt = when;
        error = message == null ? "unknown error" : message.substring(0, Math.min(1000, message.length()));
    }

    public Long getId() { return id; }
    public String getFileName() { return fileName; }
    public Status getStatus() { return status; }
    public int getRowsRead() { return rowsRead; }
    public int getRowsLoaded() { return rowsLoaded; }
    public int getRowsDuplicate() { return rowsDuplicate; }
    public int getRowsLate() { return rowsLate; }
    public int getRowsRejected() { return rowsRejected; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public String getError() { return error; }
}
