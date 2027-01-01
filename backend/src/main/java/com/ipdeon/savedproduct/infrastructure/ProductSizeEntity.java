package com.ipdeon.savedproduct.infrastructure;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.ipdeon.common.persistence.BaseTimeEntity;

@Entity
@Table(name = "product_sizes")
class ProductSizeEntity extends BaseTimeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long savedProductId;
    private String sizeLabel;

    protected ProductSizeEntity() {}

    ProductSizeEntity(long savedProductId, String sizeLabel) {
        this.savedProductId = savedProductId;
        this.sizeLabel = sizeLabel;
    }

    String label() { return sizeLabel; }

    void rename(String label) { sizeLabel = label; }

    void measurementsChanged() { markUpdated(); }

    long id() { return id; }
}
