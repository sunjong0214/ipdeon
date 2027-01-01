package com.ipdeon.savedproduct.infrastructure;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.ipdeon.wardrobe.infrastructure.MeasurementMapper.Row;

@Entity
@Table(name = "product_size_measurements")
class ProductMeasurementEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long productSizeId;
    private String part;
    private String method;
    private String measurementCondition;
    @Column(precision = 4, scale = 1)
    private BigDecimal valueCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal minCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal maxCm;

    protected ProductMeasurementEntity() {}

    ProductMeasurementEntity(long productSizeId, Row row) {
        this.productSizeId = productSizeId;
        apply(row);
    }

    void apply(Row row) {
        part = row.part();
        method = row.method();
        measurementCondition = row.condition();
        valueCm = row.value();
        minCm = row.min();
        maxCm = row.max();
    }

    long sizeId() { return productSizeId; }

    Row toRow() {
        return new Row(part, method, measurementCondition, valueCm, minCm, maxCm);
    }
}
