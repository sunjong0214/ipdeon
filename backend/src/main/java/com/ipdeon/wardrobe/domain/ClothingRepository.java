package com.ipdeon.wardrobe.domain;

public interface ClothingRepository {
    long save(long memberId, Clothing clothing, String imageKey);

    LockedClothing lockActive(long memberId, long id);

    interface LockedClothing {
        Clothing toDomain();
        void apply(Clothing clothing);
        String imageKey();
        void changeImage(String key);
        void delete();
    }
}
