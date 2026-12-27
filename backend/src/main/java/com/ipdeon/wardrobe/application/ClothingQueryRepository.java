package com.ipdeon.wardrobe.application;

import java.util.List;

import com.ipdeon.wardrobe.domain.Category;

public interface ClothingQueryRepository {
    List<ClothingSummary> findActive(long memberId, Category category);

    ClothingDetail detail(long memberId, long id);

    String imageKey(long memberId, long id);
}
