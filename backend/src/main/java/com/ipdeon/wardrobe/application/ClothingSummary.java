package com.ipdeon.wardrobe.application;

import java.math.BigDecimal;
import java.util.Map;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.FitStatus;

public record ClothingSummary(long id, String name, Category category, String sizeLabel, FitStatus fitStatus,
                              String imageUrl, Map<String, BigDecimal> measurements) {
}
