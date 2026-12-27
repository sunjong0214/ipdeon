package com.ipdeon.wardrobe.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.ClothingChanges;
import com.ipdeon.wardrobe.domain.ClothingRepository;

@Service
public class ClothingUpdateService {
    private final ClothingRepository clothes;

    public ClothingUpdateService(ClothingRepository clothes) {
        this.clothes = clothes;
    }

    @Transactional
    public Clothing update(long memberId, long id, ClothingChanges changes) {
        var locked = clothes.lockActive(memberId, id);
        var current = locked.toDomain();
        var updated = current.change(changes);
        if (!updated.equals(current)) locked.apply(updated);
        return updated;
    }
}
