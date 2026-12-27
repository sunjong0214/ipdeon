package com.ipdeon.wardrobe.application;

import com.ipdeon.wardrobe.domain.Clothing;

public record ClothingDetail(Clothing clothing, boolean hasImage) {
    public static String imageUrl(long id, boolean present) {
        return present ? "/api/v1/clothes/" + id + "/image" : null;
    }
}
