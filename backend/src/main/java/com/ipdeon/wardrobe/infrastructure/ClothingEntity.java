package com.ipdeon.wardrobe.infrastructure;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.ipdeon.common.persistence.BaseTimeEntity;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.DissatisfactionReason;
import com.ipdeon.wardrobe.domain.FitStatus;

@Entity
@Table(name = "clothes")
class ClothingEntity extends BaseTimeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long memberId;
    private String name;
    private String brand;
    @Column(length = 2048)
    private String productUrl;
    private String sizeLabel;
    private String imageKey;
    private LocalDateTime deletedAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Category category;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private FitStatus fitStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private DissatisfactionReason dissatisfactionReason;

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

    ClothingEntity(long memberId, Clothing clothing) {
        this.memberId = memberId;
        name = clothing.name();
        category = clothing.category();
        brand = clothing.brand();
        sizeLabel = clothing.sizeLabel();
        productUrl = clothing.productUrl();
        fitStatus = clothing.fitStatus();
        dissatisfactionReason = clothing.dissatisfactionReason();
        var cm = clothing.measurements().values();
        lengthCm = cm.get("lengthCm");
        hemWidthCm = cm.get("hemWidthCm");
        shoulderWidthCm = cm.get("shoulderWidthCm");
        chestWidthCm = cm.get("chestWidthCm");
        sleeveLengthCm = cm.get("sleeveLengthCm");
        armholeCm = cm.get("armholeCm");
        waistWidthCm = cm.get("waistWidthCm");
        hipWidthCm = cm.get("hipWidthCm");
        thighWidthCm = cm.get("thighWidthCm");
        riseCm = cm.get("riseCm");
    }

    long id() {
        return id;
    }
}
