package com.ipdeon.wardrobe.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.wardrobe.domain.ClothingRepository;

@Service
public class ClothingDeleteService {
    private final ClothingRepository clothes;

    public ClothingDeleteService(ClothingRepository clothes) {
        this.clothes = clothes;
    }

    @Transactional
    public void delete(long memberId, long id) {
        clothes.lockActive(memberId, id).delete();
    }
}
