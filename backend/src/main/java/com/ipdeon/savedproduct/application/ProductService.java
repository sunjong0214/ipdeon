package com.ipdeon.savedproduct.application;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.image.application.ImageStorage;
import com.ipdeon.image.application.ImageUploadService;
import com.ipdeon.image.application.ImageValidator;
import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.savedproduct.domain.Product;
import com.ipdeon.savedproduct.domain.ProductRepository;

@Service
public class ProductService {
    private final ProductRepository products;
    private final ImageUploadService uploads;
    private final ImageStorage storage;

    public ProductService(ProductRepository products, ImageUploadService uploads, ImageStorage storage) {
        this.products = products;
        this.uploads = uploads;
        this.storage = storage;
    }

    @Transactional
    public ProductRepository.Created create(long memberId, Product product, Photo image) {
        String key = image == null ? null : uploads.save(memberId, image);
        return products.insert(memberId, product, key);
    }

    public Photo image(long memberId, long productId) {
        var key = products.imageKey(memberId, productId).orElseThrow(NotFound::new);
        try {
            var bytes = storage.read(key);
            return new Photo(bytes, ImageValidator.detectType(bytes));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public static class NotFound extends RuntimeException {}
}
