package com.ipdeon.wardrobe.domain;

public interface ClothingRepository {
    long save(long memberId, Clothing clothing);

    LockedClothing lockActive(long memberId, long id);

    interface LockedClothing {
        Clothing toDomain();
        void apply(Clothing clothing);
        void delete();
    }
}
