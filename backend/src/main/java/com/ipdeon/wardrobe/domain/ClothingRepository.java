package com.ipdeon.wardrobe.domain;

public interface ClothingRepository {
    long save(long memberId, Clothing clothing);
}
