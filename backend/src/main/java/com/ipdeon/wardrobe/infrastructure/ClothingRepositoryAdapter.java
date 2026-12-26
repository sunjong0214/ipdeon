package com.ipdeon.wardrobe.infrastructure;

import org.springframework.stereotype.Repository;

import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.ClothingRepository;

@Repository
class ClothingRepositoryAdapter implements ClothingRepository {
    private final ClothingJpaRepository clothes;

    ClothingRepositoryAdapter(ClothingJpaRepository clothes) {
        this.clothes = clothes;
    }

    @Override
    public long save(long memberId, Clothing clothing) {
        return clothes.save(new ClothingEntity(memberId, clothing)).id();
    }
}
