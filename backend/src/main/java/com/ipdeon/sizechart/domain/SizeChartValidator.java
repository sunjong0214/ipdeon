package com.ipdeon.sizechart.domain;

import java.math.BigDecimal;

public final class SizeChartValidator {
    private SizeChartValidator() {}

    static BigDecimal value(String text) {
        if (!text.matches("(?:\\d+(?:\\.\\d)?|\\.\\d)")) return null;
        var number = new BigDecimal(text);
        return number.signum() > 0 && number.compareTo(BigDecimal.valueOf(300)) <= 0 ? number : null;
    }

    static boolean otherUnit(String label) {
        return MeasurementDictionary.compact(label).matches(".*(?:인치|inch|[\"″]|mm|밀리미터|\\bin\\b|\\din).*");
    }
}
