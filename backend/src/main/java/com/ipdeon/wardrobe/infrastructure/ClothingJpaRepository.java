package com.ipdeon.wardrobe.infrastructure;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.FitStatus;

interface ClothingJpaRepository extends Repository<ClothingEntity, Long> {
    ClothingEntity save(ClothingEntity clothing);

    Optional<ClothingEntity> findByMemberIdAndIdAndDeletedAtIsNull(long memberId, long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ClothingEntity> findLockedByMemberIdAndIdAndDeletedAtIsNull(long memberId, long id);

    List<Row> findByMemberIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(long memberId);

    List<Row> findByMemberIdAndDeletedAtIsNullAndCategoryOrderByUpdatedAtDescIdDesc(long memberId, Category category);

    record Row(Long id, String name, Category category, String sizeLabel, FitStatus fitStatus, String imageKey,
               MeasurementEmbeddable measurements) {
    }
}
