package com.ipdeon.wardrobe.domain;

import java.net.URI;
import java.net.URISyntaxException;

public record Clothing(String name, Category category, String brand, String sizeLabel, String productUrl,
                       Measurements measurements, FitStatus fitStatus, DissatisfactionReason dissatisfactionReason) {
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
        measurements.validateFor(category);
        if (fitStatus != FitStatus.DISLIKE && dissatisfactionReason != null) {
            throw new InvalidClothing("dissatisfactionReason", "마음에 안 들어요를 선택한 경우에만 사유를 입력할 수 있어요.");
        }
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
