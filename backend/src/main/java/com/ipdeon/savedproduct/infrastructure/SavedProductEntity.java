package com.ipdeon.savedproduct.infrastructure;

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
import com.ipdeon.savedproduct.domain.Product;
import com.ipdeon.savedproduct.domain.ProductRepository;
import com.ipdeon.wardrobe.domain.Category;

@Entity
@Table(name = "saved_products")
class SavedProductEntity extends BaseTimeEntity implements ProductRepository.Locked {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long memberId;
    private String name;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Category category;
    private String brand;
    @Column(length = 2048)
    private String productUrl;
    private Integer price;
    private String imageKey;
    private LocalDateTime deletedAt;

    protected SavedProductEntity() {}

    SavedProductEntity(long memberId, Product product, String imageKey) {
        this.memberId = memberId;
        apply(product, imageKey, false);
    }

    @Override
    public String imageKey() { return imageKey; }

    @Override
    public void delete() {
        deletedAt = LocalDateTime.now();
        imageKey = null;
    }

    @Override
    public void apply(Product product, String imageKey, boolean sizesChanged) {
        if (sizesChanged) markUpdated();
        this.name = product.name();
        this.category = product.category();
        this.brand = product.brand();
        this.productUrl = product.productUrl();
        this.price = product.price();
        this.imageKey = imageKey;
    }

    long id() { return id; }
}
