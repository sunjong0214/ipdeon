package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.Map;

public record Measurements(Map<String, BigDecimal> values) {
    private static final BigDecimal MIN = new BigDecimal("0.1");
    private static final BigDecimal MAX = new BigDecimal("300.0");

    public Measurements {
        values.forEach((part, cm) -> {
            if (cm == null || cm.scale() > 1 || cm.compareTo(MIN) < 0 || cm.compareTo(MAX) > 0) {
                throw new InvalidClothing("measurements." + part, "0.1~300cm 사이에서 소수점 첫째 자리까지 입력해 주세요.");
            }
        });
        values = Map.copyOf(values);
    }

    void validateFor(Category category) {
        for (String part : values.keySet()) {
            if (!category.accepts(part)) {
                throw new InvalidClothing("measurements." + part, "선택한 대분류에 없는 부위예요.");
            }
        }
    }
}
