package com.ipdeon.wardrobe.domain;

import java.net.URI;
import java.net.URISyntaxException;

public final class ItemFields {
    private ItemFields() {}

    public static void checkUrl(String productUrl) {
        if (productUrl != null) {
            checkLength("productUrl", productUrl, 2048);
            if (!validUrl(productUrl)) {
                throw new InvalidClothing("productUrl", "http:// 또는 https://로 시작하는 상품 주소를 입력해 주세요.");
            }
        }
    }

    public static void checkLength(String field, String value, int max) {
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
