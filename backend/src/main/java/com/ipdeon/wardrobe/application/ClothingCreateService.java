package com.ipdeon.wardrobe.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.image.application.ImageUploadService;
import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.savedproduct.domain.ProductRepository;
import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.ClothingNotFound;
import com.ipdeon.wardrobe.domain.ClothingRepository;

@Service
public class ClothingCreateService {
    public record PurchaseSource(long savedProductId, long sizeId) {}

    private final ClothingRepository clothes;
    private final ProductRepository products;
    private final ImageUploadService uploads;

    public ClothingCreateService(ClothingRepository clothes, ProductRepository products, ImageUploadService uploads) {
        this.clothes = clothes;
        this.products = products;
        this.uploads = uploads;
    }

    @Transactional
    public long create(long memberId, Clothing clothing, Photo image, PurchaseSource source) {
        if (source != null && !products.lockPurchaseSource(memberId, source.savedProductId(), source.sizeId())) {
            throw new ClothingNotFound();
        }
        String key = image == null ? null : uploads.save(memberId, image);
        return clothes.save(memberId, clothing, key);
    }
}
