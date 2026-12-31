package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.Map;

public sealed interface Measurement permits TopMeasurement, BottomMeasurement {
    Category category();
    Map<String, BigDecimal> values();

    static void validate(String part, BigDecimal cm) {
        if (cm != null && (cm.scale() > 1 || cm.compareTo(BigDecimal.valueOf(1, 1)) < 0
                || cm.compareTo(BigDecimal.valueOf(300)) > 0)) {
            throw new InvalidClothing("measurements." + part, "0.1~300cm 사이에서 소수점 첫째 자리까지 입력해 주세요.");
        }
    }

    static Measurement from(Category category, Map<String, BigDecimal> values) {
        if (category == null) {
            throw new InvalidClothing("category", "상의 또는 하의를 선택해 주세요.");
        }
        values.keySet().forEach(category::requirePart);
        var length = values.get("lengthCm");
        var hem = values.get("hemWidthCm");
        return switch (category) {
            case TOP -> new TopMeasurement(length, hem, values.get("shoulderWidthCm"), values.get("chestWidthCm"),
                    values.get("sleeveLengthCm"), values.get("armholeCm"));
            case BOTTOM -> new BottomMeasurement(length, hem, values.get("waistWidthCm"), values.get("hipWidthCm"),
                    values.get("thighWidthCm"), values.get("riseCm"),
                    values.get("waistMinCm"), values.get("waistMaxCm"));
        };
    }
}
