package com.ipdeon.wardrobe.application;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.stereotype.Service;

import com.ipdeon.image.application.ImageStorage;
import com.ipdeon.image.application.ImageValidator;

@Service
public class ClothingImageQueryService {
    private final ClothingQueryRepository clothes;
    private final ImageStorage storage;

    public ClothingImageQueryService(ClothingQueryRepository clothes, ImageStorage storage) {
        this.clothes = clothes;
        this.storage = storage;
    }

    public ImageValidator.Photo read(long memberId, long id) {
        String key = clothes.imageKey(memberId, id);
        try {
            return contents(key);
        } catch (IOException first) {
            // 교체와 조회가 겹쳤다면 새 DB 조회로 현재 키를 확인한다.
            String latest = clothes.imageKey(memberId, id);
            if (key.equals(latest)) throw new UncheckedIOException(first);
            try {
                return contents(latest);
            } catch (IOException failed) {
                throw new UncheckedIOException(failed);
            }
        }
    }

    private ImageValidator.Photo contents(String key) throws IOException {
        byte[] bytes = storage.read(key);
        return new ImageValidator.Photo(bytes, ImageValidator.detectType(bytes));
    }
}
