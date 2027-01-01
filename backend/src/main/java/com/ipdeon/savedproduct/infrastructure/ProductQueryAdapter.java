package com.ipdeon.savedproduct.infrastructure;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

import com.ipdeon.savedproduct.application.ProductQueryRepository;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.infrastructure.MeasurementMapper;

@Repository
class ProductQueryAdapter implements ProductQueryRepository {
    private final EntityManager em;

    ProductQueryAdapter(EntityManager em) {
        this.em = em;
    }

    private record ListRow(Long id, String name, Category category, String brand, Integer price,
                           Boolean hasImage, Long sizeId, String label) {}

    @Override
    public List<Summary> list(long memberId) {
        var rows = em.createQuery("""
                select p.id, p.name, p.category, p.brand, p.price, p.imageKey is not null, s.id, s.sizeLabel
                from SavedProductEntity p
                left join ProductSizeEntity s on s.savedProductId = p.id
                where p.memberId = :member and p.deletedAt is null
                order by p.updatedAt desc, p.id desc, s.id
                """, ListRow.class).setParameter("member", memberId).getResultList();
        return rows.stream().collect(Collectors.groupingBy(ListRow::id, LinkedHashMap::new, Collectors.toList()))
                .values().stream().map(group -> {
                    var p = group.getFirst();
                    // 표기가 없는 사이즈도 행이 있으면 순서를 유지한다.
                    var labels = group.stream().filter(row -> row.sizeId() != null).map(ListRow::label).toList();
                    return new Summary(p.id(), p.name(), p.category(), p.brand(), p.price(), p.hasImage(), labels);
                }).toList();
    }

    private record DetailRow(Long id, String name, Category category, String brand, String productUrl, Integer price,
                             Boolean hasImage, Long sizeId, String label, ProductMeasurementEntity measurement) {}

    @Override
    public Optional<Detail> detail(long memberId, long productId) {
        var rows = em.createQuery("""
                select p.id, p.name, p.category, p.brand, p.productUrl, p.price, p.imageKey is not null,
                       s.id, s.sizeLabel, m
                from SavedProductEntity p
                left join ProductSizeEntity s on s.savedProductId = p.id
                left join ProductMeasurementEntity m on m.productSizeId = s.id
                where p.id = :id and p.memberId = :member and p.deletedAt is null
                order by s.id, m.id
                """, DetailRow.class).setParameter("member", memberId).setParameter("id", productId).getResultList();
        if (rows.isEmpty()) return Optional.empty();
        var p = rows.getFirst();
        var sizes = rows.stream().filter(row -> row.sizeId() != null)
                .collect(Collectors.groupingBy(DetailRow::sizeId, LinkedHashMap::new, Collectors.toList()))
                .values().stream().map(group -> {
                    var s = group.getFirst();
                    var parts = group.stream().filter(row -> row.measurement() != null)
                            .map(row -> row.measurement().toRow()).toList();
                    return new Size(s.sizeId(), s.label(), MeasurementMapper.fromRows(p.category(), parts));
                }).toList();
        return Optional.of(new Detail(p.id(), p.name(), p.category(), p.brand(), p.productUrl(),
                p.price(), p.hasImage(), sizes));
    }
}
