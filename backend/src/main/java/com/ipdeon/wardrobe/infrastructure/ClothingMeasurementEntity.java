package com.ipdeon.wardrobe.infrastructure;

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

@Entity
@Table(name = "clothing_measurements")
class ClothingMeasurementEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clothing_id")
    private ClothingEntity clothing;

    private String part;
    private String method;
    private String measurementCondition;

    @Column(precision = 4, scale = 1)
    private BigDecimal valueCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal minCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal maxCm;

    protected ClothingMeasurementEntity() {
    }

    ClothingMeasurementEntity(ClothingEntity clothing, String part, String method, BigDecimal valueCm) {
        this.clothing = clothing;
        this.part = part;
        this.method = method;
        this.measurementCondition = "DEFAULT";
        this.valueCm = valueCm;
    }

    boolean isDefaultValue(String part, String method) {
        return valueCm != null && "DEFAULT".equals(measurementCondition)
                && this.part.equals(part) && this.method.equals(method);
    }

    MeasurementMapper.Row toRow() {
        return new MeasurementMapper.Row(part, method, measurementCondition, valueCm, minCm, maxCm);
    }

    static ClothingMeasurementEntity elasticWaist(ClothingEntity owner, BigDecimal min, BigDecimal max) {
        var row = new ClothingMeasurementEntity(owner, "WAIST", "FLAT", null);
        row.measurementCondition = "ELASTIC";
        row.minCm = min;
        row.maxCm = max;
        return row;
    }

    boolean isElasticWaist() {
        return "WAIST".equals(part) && "FLAT".equals(method) && "ELASTIC".equals(measurementCondition)
                && minCm != null && maxCm != null;
    }

    boolean changeRange(BigDecimal min, BigDecimal max) {
        if (minCm.compareTo(min) == 0 && maxCm.compareTo(max) == 0) return false;
        minCm = min;
        maxCm = max;
        return true;
    }

    boolean changeTo(BigDecimal value) {
        if (valueCm.compareTo(value) == 0) return false;
        valueCm = value;
        return true;
    }
}
