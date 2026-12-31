package com.ipdeon.savedproduct.infrastructure;

import java.util.ArrayList;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Repository;

import com.ipdeon.savedproduct.domain.Product;
import com.ipdeon.savedproduct.domain.ProductRepository;
import com.ipdeon.savedproduct.domain.ProductSize;
import com.ipdeon.wardrobe.infrastructure.MeasurementMapper;

@Repository
class ProductRepositoryAdapter implements ProductRepository {
    private final EntityManager em;

    ProductRepositoryAdapter(EntityManager em) {
        this.em = em;
    }

    @Override
    public Created insert(long memberId, Product product, String imageKey) {
        var saved = new SavedProductEntity(memberId, product, imageKey);
        em.persist(saved);
        var ids = new ArrayList<Long>();
        for (var size : product.sizes()) {
            var entity = new ProductSizeEntity(saved.id(), size.label());
            try {
                em.persist(entity);
            } catch (ConstraintViolationException e) {
                String key = e.getConstraintName();
                if (key != null && key.endsWith("uq_product_sizes_product_label")) {
                    throw new ProductSize.Conflict(ids.size());
                }
                throw e;
            }
            ids.add(entity.id());
            for (var row : MeasurementMapper.rows(size.measurements())) {
                em.persist(new ProductMeasurementEntity(entity.id(), row));
            }
        }
        return new Created(saved.id(), ids);
    }

    @Override
    public Optional<String> imageKey(long memberId, long productId) {
        return em.createQuery("""
                select p.imageKey from SavedProductEntity p
                where p.id = :id and p.memberId = :member and p.deletedAt is null and p.imageKey is not null
                """, String.class)
                .setParameter("id", productId).setParameter("member", memberId).getResultList().stream().findFirst();
    }
}
