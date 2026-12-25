package com.ipdeon.wardrobe.infrastructure;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Repository;

import com.ipdeon.wardrobe.application.ClothingQueryRepository;
import com.ipdeon.wardrobe.application.ClothingSummary;
import com.ipdeon.wardrobe.domain.Category;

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

    private static ClothingSummary summary(ClothingJpaRepository.Row row) {
        var measurements = new LinkedHashMap<String, BigDecimal>();
        measurements.put("lengthCm", row.lengthCm());
        measurements.put("hemWidthCm", row.hemWidthCm());
        switch (row.category()) {
            case TOP -> {
                measurements.put("shoulderWidthCm", row.shoulderWidthCm());
                measurements.put("chestWidthCm", row.chestWidthCm());
                measurements.put("sleeveLengthCm", row.sleeveLengthCm());
                measurements.put("armholeCm", row.armholeCm());
            }
            case BOTTOM -> {
                measurements.put("waistWidthCm", row.waistWidthCm());
                measurements.put("hipWidthCm", row.hipWidthCm());
                measurements.put("thighWidthCm", row.thighWidthCm());
                measurements.put("riseCm", row.riseCm());
            }
        }
        measurements.values().removeIf(Objects::isNull);
        String imageUrl = row.imageKey() == null ? null : "/api/v1/clothes/" + row.id() + "/image";
        return new ClothingSummary(row.id(), row.name(), row.category(), row.sizeLabel(), row.fitStatus(),
                imageUrl, measurements);
    }
}
