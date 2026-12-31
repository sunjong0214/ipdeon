package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public record BottomMeasurement(BigDecimal lengthCm, BigDecimal hemWidthCm,
                                BigDecimal waistWidthCm, BigDecimal hipWidthCm,
                                BigDecimal thighWidthCm, BigDecimal riseCm,
                                BigDecimal waistMinCm, BigDecimal waistMaxCm) implements Measurement {
    public BottomMeasurement(BigDecimal lengthCm, BigDecimal hemWidthCm, BigDecimal waistWidthCm,
                             BigDecimal hipWidthCm, BigDecimal thighWidthCm, BigDecimal riseCm) {
        this(lengthCm, hemWidthCm, waistWidthCm, hipWidthCm, thighWidthCm, riseCm, null, null);
    }

    public BottomMeasurement {
        Measurement.validate("lengthCm", lengthCm);
        Measurement.validate("hemWidthCm", hemWidthCm);
        Measurement.validate("waistWidthCm", waistWidthCm);
        Measurement.validate("waistMinCm", waistMinCm);
        Measurement.validate("waistMaxCm", waistMaxCm);
        if ((waistMinCm == null) != (waistMaxCm == null)) {
            throw new InvalidClothing(waistMinCm == null ? "measurements.waistMinCm" : "measurements.waistMaxCm",
                    "밴딩 허리의 최소와 최대를 모두 입력해 주세요.");
        }
        if (waistMinCm != null && waistWidthCm != null) {
            throw new InvalidClothing("measurements.waistWidthCm", "허리는 일반과 밴딩 중 한 가지로 입력해 주세요.");
        }
        if (waistMinCm != null && waistMinCm.compareTo(waistMaxCm) > 0) {
            throw new InvalidClothing("measurements.waistMaxCm", "최대는 최소 이상이어야 해요.");
        }
        Measurement.validate("hipWidthCm", hipWidthCm);
        Measurement.validate("thighWidthCm", thighWidthCm);
        Measurement.validate("riseCm", riseCm);
    }

    @Override
    public Category category() {
        return Category.BOTTOM;
    }

    @Override
    public Map<String, BigDecimal> values() {
        var values = new LinkedHashMap<String, BigDecimal>();
        if (lengthCm != null) values.put("lengthCm", lengthCm);
        if (hemWidthCm != null) values.put("hemWidthCm", hemWidthCm);
        if (waistWidthCm != null) values.put("waistWidthCm", waistWidthCm);
        if (waistMinCm != null) {
            values.put("waistMinCm", waistMinCm);
            values.put("waistMaxCm", waistMaxCm);
        }
        if (hipWidthCm != null) values.put("hipWidthCm", hipWidthCm);
        if (thighWidthCm != null) values.put("thighWidthCm", thighWidthCm);
        if (riseCm != null) values.put("riseCm", riseCm);
        return values;
    }
}
