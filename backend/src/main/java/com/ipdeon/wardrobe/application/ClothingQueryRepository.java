package com.ipdeon.wardrobe.application;

import java.util.List;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Clothing;

public interface ClothingQueryRepository {
    List<ClothingSummary> findActive(long memberId, Category category);

    Clothing detail(long memberId, long id);
}
