package com.ipdeon.wardrobe.infrastructure;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.FitStatus;

interface ClothingJpaRepository extends Repository<ClothingEntity, Long> {
    ClothingEntity save(ClothingEntity clothing);

    Optional<ClothingEntity> findByMemberIdAndIdAndDeletedAtIsNull(long memberId, long id);

    @Query("select c.imageKey from ClothingEntity c where c.memberId = ?1 and c.id = ?2 and c.deletedAt is null")
    Optional<String> findImageKey(long memberId, long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ClothingEntity> findLockedByMemberIdAndIdAndDeletedAtIsNull(long memberId, long id);

    List<Row> findByMemberIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(long memberId);

    List<Row> findByMemberIdAndDeletedAtIsNullAndCategoryOrderByUpdatedAtDescIdDesc(long memberId, Category category);

    @Query("select m.clothing.id, m from ClothingMeasurementEntity m where m.clothing.id in :ids")
    List<PartRow> findMeasurements(List<Long> ids);

    record PartRow(Long clothingId, ClothingMeasurementEntity measurement) {
    }

    record Row(Long id, String name, Category category, String sizeLabel, FitStatus fitStatus, String imageKey) {
    }
}
