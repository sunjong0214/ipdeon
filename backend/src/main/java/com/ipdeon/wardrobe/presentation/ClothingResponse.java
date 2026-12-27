package com.ipdeon.wardrobe.presentation;

import java.math.BigDecimal;
import java.util.Map;

import com.ipdeon.wardrobe.application.ClothingDetail;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.DissatisfactionReason;
import com.ipdeon.wardrobe.domain.FitStatus;

record ClothingResponse(long id, String name, Category category, String brand, String sizeLabel, String productUrl,
                        Map<String, BigDecimal> measurements, FitStatus fitStatus,
                        DissatisfactionReason dissatisfactionReason, String imageUrl) {
    static ClothingResponse from(long id, ClothingDetail detail) {
        var clothing = detail.clothing();
        return new ClothingResponse(id, clothing.name(), clothing.category(), clothing.brand(), clothing.sizeLabel(),
                clothing.productUrl(), clothing.measurements().values(), clothing.fitStatus(),
                clothing.dissatisfactionReason(), ClothingDetail.imageUrl(id, detail.hasImage()));
    }
}
