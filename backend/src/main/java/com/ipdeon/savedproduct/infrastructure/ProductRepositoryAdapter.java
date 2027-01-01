package com.ipdeon.savedproduct.infrastructure;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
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
        for (var size : product.sizes()) ids.add(addSize(saved.id(), size, ids.size()));
        return new Created(saved.id(), ids);
    }

    private long addSize(long productId, ProductSize size, int index) {
        var entity = new ProductSizeEntity(productId, size.label());
        try {
            em.persist(entity);
        } catch (ConstraintViolationException e) {
            throw translate(e, index);
        }
        for (var row : MeasurementMapper.rows(size.measurements())) {
            em.persist(new ProductMeasurementEntity(entity.id(), row));
        }
        return entity.id();
    }

    private RuntimeException translate(ConstraintViolationException e, int index) {
        String key = e.getConstraintName();
        if (key != null && key.endsWith("uq_product_sizes_product_label")) return new ProductSize.Conflict(index);
        return e;
    }

    @Override
    public Optional<Locked> lockActive(long memberId, long productId) {
        return Optional.ofNullable(em.createQuery("""
                select p from SavedProductEntity p
                where p.id = :id and p.memberId = :member and p.deletedAt is null
                """, SavedProductEntity.class).setParameter("id", productId).setParameter("member", memberId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getSingleResultOrNull());
    }

    @Override
    public boolean lockPurchaseSource(long memberId, long productId, long sizeId) {
        // 상품 수정·삭제와 같은 순서로 부모부터 잠가 등록이 끝날 때까지 원본을 유지한다.
        if (lockActive(memberId, productId).isEmpty()) return false;
        return em.createQuery("""
                select s from ProductSizeEntity s where s.savedProductId = :product and s.id = :size
                """, ProductSizeEntity.class).setParameter("product", productId).setParameter("size", sizeId)
                .setLockMode(LockModeType.PESSIMISTIC_READ).getSingleResultOrNull() != null;
    }

    @Override
    public void editSizes(long productId, boolean categoryChanged, Set<Long> removed,
                          Map<Long, ProductSize> changed, List<ProductSize> added) {
        var ids = new HashSet<>(removed);
        ids.addAll(changed.keySet());
        if (!ids.isEmpty()) {
            var sizes = em.createQuery("""
                    select s from ProductSizeEntity s where s.savedProductId = :product and s.id in :ids
                    """, ProductSizeEntity.class).setParameter("product", productId).setParameter("ids", ids)
                    .getResultList();
            if (sizes.size() != ids.size()) throw new IllegalStateException("상품 사이즈 불일치");
            var measurements = em.createQuery("""
                    select m from ProductMeasurementEntity m where m.productSizeId in :ids
                    """, ProductMeasurementEntity.class).setParameter("ids", ids).getResultList().stream()
                    .collect(Collectors.groupingBy(ProductMeasurementEntity::sizeId));

            // 표기 교환과 삭제한 표기의 재사용 전에 기존 유일 키를 먼저 비운다.
            for (var size : sizes) {
                var next = changed.get(size.id());
                if (next == null || !Objects.equals(next.label(), size.label())) size.rename(null);
                if (removed.contains(size.id())) measurements.getOrDefault(size.id(), List.of()).forEach(em::remove);
            }
            em.flush();
            for (var size : sizes) {
                if (removed.contains(size.id())) {
                    em.remove(size);
                } else {
                    var next = changed.get(size.id());
                    size.rename(next.label());
                    syncMeasurements(size, measurements.getOrDefault(size.id(), List.of()), next, categoryChanged);
                }
            }
            try {
                em.flush();
            } catch (ConstraintViolationException e) {
                throw translate(e, 0);
            }
        }
        for (int i = 0; i < added.size(); i++) addSize(productId, added.get(i), i);
    }

    private void syncMeasurements(ProductSizeEntity size, List<ProductMeasurementEntity> rows,
                                  ProductSize next, boolean categoryChanged) {
        var remaining = new ArrayList<>(MeasurementMapper.rows(next.measurements()));
        boolean changed = false;
        for (var entity : rows) {
            var old = entity.toRow();
            // 현재 API로 읽지 않는 측정 방식·조건은 부분 수정에서 건드리지 않는다.
            if (!categoryChanged && !MeasurementMapper.supports(next.measurements().category(), old)) continue;
            var replacement = remaining.stream().filter(r -> r.part().equals(old.part())
                    && r.method().equals(old.method()) && r.condition().equals(old.condition())).findFirst();
            if (replacement.isPresent()) {
                var row = replacement.get();
                remaining.remove(row);
                if (!row.equals(old)) {
                    entity.apply(row);
                    changed = true;
                }
            } else {
                em.remove(entity);
                changed = true;
            }
        }
        for (var row : remaining) em.persist(new ProductMeasurementEntity(size.id(), row));
        if (changed || !remaining.isEmpty()) size.measurementsChanged();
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
