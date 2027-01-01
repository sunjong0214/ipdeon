package com.ipdeon.savedproduct.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.image.application.ImageDeletionService;
import com.ipdeon.image.application.ImageUploadService;
import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.savedproduct.domain.ProductRepository;
import com.ipdeon.wardrobe.domain.InvalidClothing;

@Service
public class ProductUpdateService {
    private final ProductRepository products;
    private final ProductQueryService queries;
    private final ImageUploadService uploads;
    private final ImageDeletionService deletions;

    public ProductUpdateService(ProductRepository products, ProductQueryService queries,
                                ImageUploadService uploads, ImageDeletionService deletions) {
        this.products = products;
        this.queries = queries;
        this.uploads = uploads;
        this.deletions = deletions;
    }

    @Transactional
    public ProductQueryRepository.Detail update(long memberId, long id, ProductChanges changes,
                                                Photo photo, boolean removeImage) {
        if (photo != null && removeImage) throw new InvalidClothing("removeImage", "사진 교체와 제거 중 하나만 선택해 주세요.");
        var locked = products.lockActive(memberId, id).orElseThrow(ProductService.NotFound::new);
        var current = queries.detail(memberId, id);
        var plan = changes.apply(current);
        if (plan.sizesChanged()) {
            products.editSizes(id, current.category() != plan.product().category(), plan.removed(), plan.changed(), plan.added());
        }
        String key = locked.imageKey();
        if (photo != null || removeImage) {
            key = photo == null ? null : uploads.save(memberId, photo);
            deletions.detach(memberId, locked.imageKey());
        }
        locked.apply(plan.product(), key, plan.sizesChanged());
        return queries.detail(memberId, id);
    }
}
