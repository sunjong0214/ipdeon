package com.ipdeon.wardrobe.infrastructure;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.ipdeon.common.persistence.BaseTimeEntity;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.FitStatus;

@Entity
@Table(name = "clothes")
class ClothingEntity extends BaseTimeEntity {
    @Id
    private Long id;
    private Long memberId;
    private String name;
    private String sizeLabel;
    private String imageKey;
    private LocalDateTime deletedAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Category category;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private FitStatus fitStatus;

    @Column(precision = 4, scale = 1)
    private BigDecimal lengthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal hemWidthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal shoulderWidthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal chestWidthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal sleeveLengthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal armholeCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal waistWidthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal hipWidthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal thighWidthCm;
    @Column(precision = 4, scale = 1)
    private BigDecimal riseCm;

    protected ClothingEntity() {
    }
}
