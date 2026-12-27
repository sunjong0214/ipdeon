package com.ipdeon.wardrobe.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.image.application.ImageUploadService;
import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.ClothingRepository;

@Service
public class ClothingCreateService {
    private final ClothingRepository clothes;
    private final ImageUploadService uploads;

    public ClothingCreateService(ClothingRepository clothes, ImageUploadService uploads) {
        this.clothes = clothes;
        this.uploads = uploads;
    }

    @Transactional
    public long create(long memberId, Clothing clothing, Photo image) {
        String key = image == null ? null : uploads.save(memberId, image);
        return clothes.save(memberId, clothing, key);
    }
}
