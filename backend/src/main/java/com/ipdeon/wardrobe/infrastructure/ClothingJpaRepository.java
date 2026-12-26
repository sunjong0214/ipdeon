package com.ipdeon.wardrobe.infrastructure;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.repository.Repository;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.FitStatus;

interface ClothingJpaRepository extends Repository<ClothingEntity, Long> {
    ClothingEntity save(ClothingEntity clothing);

    List<Row> findByMemberIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(long memberId);

    List<Row> findByMemberIdAndDeletedAtIsNullAndCategoryOrderByUpdatedAtDescIdDesc(long memberId, Category category);

    record Row(Long id, String name, Category category, String sizeLabel, FitStatus fitStatus, String imageKey,
               BigDecimal lengthCm, BigDecimal hemWidthCm, BigDecimal shoulderWidthCm, BigDecimal chestWidthCm,
               BigDecimal sleeveLengthCm, BigDecimal armholeCm, BigDecimal waistWidthCm, BigDecimal hipWidthCm,
               BigDecimal thighWidthCm, BigDecimal riseCm) {
    }
}
