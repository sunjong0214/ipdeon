package com.ipdeon.wardrobe.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.image.application.ImageDeletionService;
import com.ipdeon.image.application.ImageUploadService;
import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.wardrobe.domain.ClothingChanges;
import com.ipdeon.wardrobe.domain.ClothingRepository;
import com.ipdeon.wardrobe.domain.InvalidClothing;

@Service
public class ClothingUpdateService {
    private final ClothingRepository clothes;
    private final ImageUploadService uploads;
    private final ImageDeletionService deletions;

    public ClothingUpdateService(ClothingRepository clothes, ImageUploadService uploads, ImageDeletionService deletions) {
        this.clothes = clothes;
        this.uploads = uploads;
        this.deletions = deletions;
    }

    @Transactional
    public ClothingDetail update(long memberId, long id, ClothingChanges changes, Photo image, boolean removeImage) {
        if (removeImage && image != null) {
            throw new InvalidClothing("removeImage", "사진 교체와 제거 중 하나만 선택해 주세요.");
        }
        var locked = clothes.lockActive(memberId, id);
        var current = locked.toDomain();
        var updated = current.change(changes);
        if (!updated.equals(current)) locked.apply(updated);
        if (image != null || removeImage) {
            String next = image == null ? null : uploads.save(memberId, image);
            deletions.detach(memberId, locked.imageKey());
            locked.changeImage(next);
        }
        return new ClothingDetail(updated, locked.imageKey() != null);
    }
}
