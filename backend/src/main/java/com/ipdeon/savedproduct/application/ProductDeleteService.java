package com.ipdeon.savedproduct.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.image.application.ImageDeletionService;
import com.ipdeon.savedproduct.domain.ProductRepository;

@Service
public class ProductDeleteService {
    private final ProductRepository products;
    private final ImageDeletionService deletions;

    public ProductDeleteService(ProductRepository products, ImageDeletionService deletions) {
        this.products = products;
        this.deletions = deletions;
    }

    @Transactional
    public void delete(long memberId, long id) {
        var locked = products.lockActive(memberId, id).orElseThrow(ProductService.NotFound::new);
        deletions.detach(memberId, locked.imageKey());
        locked.delete();
    }
}
