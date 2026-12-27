package com.ipdeon.wardrobe.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.image.application.ImageDeletionService;
import com.ipdeon.wardrobe.domain.ClothingRepository;

@Service
public class ClothingDeleteService {
    private final ClothingRepository clothes;
    private final ImageDeletionService images;

    public ClothingDeleteService(ClothingRepository clothes, ImageDeletionService images) {
        this.clothes = clothes;
        this.images = images;
    }

    @Transactional
    public void delete(long memberId, long id) {
        var locked = clothes.lockActive(memberId, id);
        images.detach(memberId, locked.imageKey());
        locked.delete();
    }
}
