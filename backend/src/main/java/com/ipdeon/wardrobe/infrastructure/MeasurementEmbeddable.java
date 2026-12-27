package com.ipdeon.wardrobe.infrastructure;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
record MeasurementEmbeddable(
        @Column(precision = 4, scale = 1) BigDecimal lengthCm,
        @Column(precision = 4, scale = 1) BigDecimal hemWidthCm,
        @Column(precision = 4, scale = 1) BigDecimal shoulderWidthCm,
        @Column(precision = 4, scale = 1) BigDecimal chestWidthCm,
        @Column(precision = 4, scale = 1) BigDecimal sleeveLengthCm,
        @Column(precision = 4, scale = 1) BigDecimal armholeCm,
        @Column(precision = 4, scale = 1) BigDecimal waistWidthCm,
        @Column(precision = 4, scale = 1) BigDecimal hipWidthCm,
        @Column(precision = 4, scale = 1) BigDecimal thighWidthCm,
        @Column(precision = 4, scale = 1) BigDecimal riseCm) {
}
