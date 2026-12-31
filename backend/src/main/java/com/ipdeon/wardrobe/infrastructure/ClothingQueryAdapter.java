package com.ipdeon.wardrobe.infrastructure;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Repository;

import com.ipdeon.wardrobe.application.ClothingDetail;
import com.ipdeon.wardrobe.application.ClothingQueryRepository;
import com.ipdeon.wardrobe.application.ClothingSummary;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.ClothingNotFound;
import com.ipdeon.wardrobe.infrastructure.ClothingJpaRepository.PartRow;

@Repository
class ClothingQueryAdapter implements ClothingQueryRepository {
    private final ClothingJpaRepository clothes;

    ClothingQueryAdapter(ClothingJpaRepository clothes) {
        this.clothes = clothes;
    }

    @Override
    public List<ClothingSummary> findActive(long memberId, Category category) {
        var rows = category == null
                ? clothes.findByMemberIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(memberId)
                : clothes.findByMemberIdAndDeletedAtIsNullAndCategoryOrderByUpdatedAtDescIdDesc(memberId, category);
        if (rows.isEmpty()) return List.of();
        var ids = rows.stream().map(ClothingJpaRepository.Row::id).toList();
        var byClothing = clothes.findMeasurements(ids).stream()
                .collect(Collectors.groupingBy(PartRow::clothingId,
                        Collectors.mapping(PartRow::measurement, Collectors.toList())));
        return rows.stream().map(row -> summary(row, byClothing.getOrDefault(row.id(), List.of()))).toList();
    }

    @Override
    public ClothingDetail detail(long memberId, long id) {
        return clothes.findByMemberIdAndIdAndDeletedAtIsNull(memberId, id)
                .map(row -> new ClothingDetail(row.toDomain(), row.imageKey() != null))
                .orElseThrow(ClothingNotFound::new);
    }

    @Override
    public String imageKey(long memberId, long id) {
        return clothes.findImageKey(memberId, id).orElseThrow(ClothingNotFound::new);
    }

    private static ClothingSummary summary(ClothingJpaRepository.Row row, List<ClothingMeasurementEntity> parts) {
        var measurements = MeasurementMapper.toDomain(row.category(), parts).values();
        String imageUrl = ClothingDetail.imageUrl(row.id(), row.imageKey() != null);
        return new ClothingSummary(row.id(), row.name(), row.category(), row.sizeLabel(), row.fitStatus(),
                imageUrl, measurements);
    }
}
