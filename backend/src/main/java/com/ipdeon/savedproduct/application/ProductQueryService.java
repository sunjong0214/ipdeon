package com.ipdeon.savedproduct.application;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.wardrobe.domain.InvalidClothing;

@Service
@Transactional(readOnly = true)
public class ProductQueryService {
    private final ProductQueryRepository products;

    public ProductQueryService(ProductQueryRepository products) {
        this.products = products;
    }

    public List<ProductQueryRepository.Summary> list(long memberId) {
        return products.list(memberId);
    }

    public ProductQueryRepository.Detail detail(long memberId, long productId) {
        if (productId < 1) throw new InvalidClothing("productId", "상품 ID는 양수여야 해요.");
        return products.detail(memberId, productId).orElseThrow(ProductService.NotFound::new);
    }
}
