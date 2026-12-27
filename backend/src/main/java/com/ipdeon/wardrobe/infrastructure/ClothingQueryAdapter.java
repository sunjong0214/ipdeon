package com.ipdeon.wardrobe.infrastructure;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.ipdeon.wardrobe.application.ClothingDetail;
import com.ipdeon.wardrobe.application.ClothingQueryRepository;
import com.ipdeon.wardrobe.application.ClothingSummary;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.ClothingNotFound;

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
        return rows.stream().map(ClothingQueryAdapter::summary).toList();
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

    private static ClothingSummary summary(ClothingJpaRepository.Row row) {
        var measurements = MeasurementMapper.toDomain(row.category(), row.measurements()).values();
        String imageUrl = ClothingDetail.imageUrl(row.id(), row.imageKey() != null);
        return new ClothingSummary(row.id(), row.name(), row.category(), row.sizeLabel(), row.fitStatus(),
                imageUrl, measurements);
    }
}
