package com.ipdeon.wardrobe.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashMap;

public record Clothing(String name, Category category, String brand, String sizeLabel, String productUrl,
                       Measurement measurements, FitStatus fitStatus, DissatisfactionReason dissatisfactionReason) {
    public Clothing {
        if (name == null || name.isBlank()) {
            throw new InvalidClothing("name", "옷 이름을 입력해 주세요.");
        }
        if (category == null) {
            throw new InvalidClothing("category", "상의 또는 하의를 선택해 주세요.");
        }
        checkLength("name", name, 100);
        checkLength("brand", brand, 100);
        checkLength("sizeLabel", sizeLabel, 30);
        if (sizeLabel != null && sizeLabel.isBlank()) {
            sizeLabel = null;
        }
        if (productUrl != null) {
            checkLength("productUrl", productUrl, 2048);
            if (!validUrl(productUrl)) {
                throw new InvalidClothing("productUrl", "http:// 또는 https://로 시작하는 상품 주소를 입력해 주세요.");
            }
        }
        if (measurements.category() != category) {
            throw new InvalidClothing("measurements", "대분류에 맞는 실측을 입력해 주세요.");
        }
        if (fitStatus == null) {
            throw new InvalidClothing("fitStatus", "핏 평가를 선택해 주세요.");
        }
        if (fitStatus != FitStatus.DISLIKE && dissatisfactionReason != null) {
            throw new InvalidClothing("dissatisfactionReason", "마음에 안 들어요를 선택한 경우에만 사유를 입력할 수 있어요.");
        }
    }

    public Clothing change(ClothingChanges changes) {
        var nextCategory = changes.category().or(category);
        if (nextCategory == null) {
            throw new InvalidClothing("category", "상의 또는 하의를 선택해 주세요.");
        }
        var parts = new LinkedHashMap<>(measurements.values());
        if (nextCategory != category) parts.clear();
        changes.measurements().forEach((part, value) -> {
            nextCategory.requirePart(part);
            if (value == null) parts.remove(part);
            else parts.put(part, value);
        });
        var nextFit = changes.fitStatus().or(fitStatus);
        var reason = changes.dissatisfactionReason().or(nextFit == FitStatus.DISLIKE ? dissatisfactionReason : null);
        return new Clothing(changes.name().or(name), nextCategory, changes.brand().or(brand),
                changes.sizeLabel().or(sizeLabel), changes.productUrl().or(productUrl),
                Measurement.from(nextCategory, parts), nextFit, reason);
    }

    private static void checkLength(String field, String value, int max) {
        if (value != null && value.codePointCount(0, value.length()) > max) {
            throw new InvalidClothing(field, max + "자 이내로 입력해 주세요.");
        }
    }

    private static boolean validUrl(String value) {
        try {
            var uri = new URI(value);
            return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) && uri.getHost() != null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }
}
