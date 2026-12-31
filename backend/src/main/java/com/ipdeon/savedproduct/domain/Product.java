package com.ipdeon.savedproduct.domain;

import java.util.List;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.ItemFields;

public record Product(String name, Category category, String brand, String productUrl, Integer price,
                      List<ProductSize> sizes) {
    public Product {
        if (name == null || name.isBlank()) throw new InvalidClothing("name", "상품명을 입력해 주세요.");
        if (category == null) throw new InvalidClothing("category", "상의 또는 하의를 선택해 주세요.");
        ItemFields.checkLength("name", name, 200);
        ItemFields.checkLength("brand", brand, 100);
        ItemFields.checkUrl(productUrl);
        if (price != null && price < 0) throw new InvalidClothing("price", "가격은 0원 이상이어야 해요.");
        sizes = List.copyOf(sizes);
        if (sizes.stream().anyMatch(size -> size.measurements().category() != category)) {
            throw new InvalidClothing("sizes", "상품 대분류에 맞는 실측을 입력해 주세요.");
        }
        ProductSize.requireUniqueLabels(sizes);
    }
}
