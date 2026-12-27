package com.ipdeon.wardrobe.application;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Clothing;

@Service
public class ClothingQueryService {
    private final ClothingQueryRepository clothes;

    public ClothingQueryService(ClothingQueryRepository clothes) {
        this.clothes = clothes;
    }

    @Transactional(readOnly = true)
    public List<ClothingSummary> list(long memberId, Category category) {
        return clothes.findActive(memberId, category);
    }

    @Transactional(readOnly = true)
    public Clothing detail(long memberId, long id) {
        return clothes.detail(memberId, id);
    }
}
