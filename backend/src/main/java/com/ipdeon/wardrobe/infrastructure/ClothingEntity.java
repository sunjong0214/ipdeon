package com.ipdeon.wardrobe.infrastructure;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.ipdeon.common.persistence.BaseTimeEntity;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.ClothingRepository.LockedClothing;
import com.ipdeon.wardrobe.domain.DissatisfactionReason;
import com.ipdeon.wardrobe.domain.FitStatus;

@Entity
@Table(name = "clothes")
class ClothingEntity extends BaseTimeEntity implements LockedClothing {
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

    @OneToMany(mappedBy = "clothing", cascade = CascadeType.PERSIST, orphanRemoval = true)
    private List<ClothingMeasurementEntity> measurements = new ArrayList<>();

    protected ClothingEntity() {
    }

    ClothingEntity(long memberId, Clothing clothing, String imageKey) {
        this.memberId = memberId;
        this.imageKey = imageKey;
        apply(clothing);
    }

    @Override
    public void apply(Clothing clothing) {
        boolean categoryChanged = category != null && category != clothing.category();
        name = clothing.name();
        category = clothing.category();
        brand = clothing.brand();
        sizeLabel = clothing.sizeLabel();
        productUrl = clothing.productUrl();
        fitStatus = clothing.fitStatus();
        dissatisfactionReason = clothing.dissatisfactionReason();
        if (MeasurementMapper.sync(this, measurements, clothing.measurements(), categoryChanged) && id != null) {
            // Child-only writes must also move the parent in the updated-at ordering.
            markUpdated();
        }
    }

    @Override
    public Clothing toDomain() {
        return new Clothing(name, category, brand, sizeLabel, productUrl,
                MeasurementMapper.toDomain(category, measurements), fitStatus, dissatisfactionReason);
    }

    @Override
    public String imageKey() {
        return imageKey;
    }

    @Override
    public void changeImage(String key) {
        this.imageKey = key;
    }

    @Override
    public void delete() {
        imageKey = null;
        deletedAt = LocalDateTime.now();
    }

    long id() {
        return id;
    }
}
