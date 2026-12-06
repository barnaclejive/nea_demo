package com.neademo.api.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A turbine. {@code code} is the external id used in files and the API (TURB014). */
@Entity
@Table(name = "turbine")
public class Turbine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 16)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "farm_id", nullable = false)
    private Farm farm;

    @Column(nullable = false, precision = 8, scale = 5)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 8, scale = 5)
    private BigDecimal longitude;

    @Column(name = "rated_power_kw", nullable = false, precision = 7, scale = 1)
    private BigDecimal ratedPowerKw;

    protected Turbine() {
    }

    public Turbine(String code) {
        this.code = code;
    }

    public void update(Farm farm, BigDecimal latitude, BigDecimal longitude, BigDecimal ratedPowerKw) {
        this.farm = farm;
        this.latitude = latitude;
        this.longitude = longitude;
        this.ratedPowerKw = ratedPowerKw;
    }

    public Integer getId() { return id; }
    public String getCode() { return code; }
    public Farm getFarm() { return farm; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public BigDecimal getRatedPowerKw() { return ratedPowerKw; }
}
