package com.ipdeon.wardrobe.infrastructure;

import org.springframework.stereotype.Repository;

import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.ClothingNotFound;
import com.ipdeon.wardrobe.domain.ClothingRepository;

@Repository
class ClothingRepositoryAdapter implements ClothingRepository {
    private final ClothingJpaRepository clothes;

    ClothingRepositoryAdapter(ClothingJpaRepository clothes) {
        this.clothes = clothes;
    }

    @Override
    public long save(long memberId, Clothing clothing, String imageKey) {
        return clothes.save(new ClothingEntity(memberId, clothing, imageKey)).id();
    }

    @Override
    public LockedClothing lockActive(long memberId, long id) {
        return clothes.findLockedByMemberIdAndIdAndDeletedAtIsNull(memberId, id).orElseThrow(ClothingNotFound::new);
    }
}
