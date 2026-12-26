package com.ipdeon.wardrobe.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.ClothingRepository;

@Service
public class ClothingCreateService {
    private final ClothingRepository clothes;

    public ClothingCreateService(ClothingRepository clothes) {
        this.clothes = clothes;
    }

    @Transactional
    public long create(long memberId, Clothing clothing) {
        return clothes.save(memberId, clothing);
    }
}
