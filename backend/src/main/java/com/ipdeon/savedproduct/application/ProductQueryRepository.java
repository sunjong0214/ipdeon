package com.ipdeon.savedproduct.application;

import java.util.List;
import java.util.Optional;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Measurement;

public interface ProductQueryRepository {
    record Summary(long id, String name, Category category, String brand, Integer price, boolean hasImage,
                   List<String> sizeLabels) {}
    record Detail(long id, String name, Category category, String brand, String productUrl, Integer price,
                  boolean hasImage, List<Size> sizes) {}
    record Size(long id, String label, Measurement measurements) {}

    List<Summary> list(long memberId);
    Optional<Detail> detail(long memberId, long productId);
}
