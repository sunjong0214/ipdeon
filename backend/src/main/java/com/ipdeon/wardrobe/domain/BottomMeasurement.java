package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public record BottomMeasurement(BigDecimal lengthCm, BigDecimal hemWidthCm,
                                BigDecimal waistWidthCm, BigDecimal hipWidthCm,
                                BigDecimal thighWidthCm, BigDecimal riseCm) implements Measurement {
    public BottomMeasurement {
        Measurement.validate("lengthCm", lengthCm);
        Measurement.validate("hemWidthCm", hemWidthCm);
        Measurement.validate("waistWidthCm", waistWidthCm);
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
        if (hipWidthCm != null) values.put("hipWidthCm", hipWidthCm);
        if (thighWidthCm != null) values.put("thighWidthCm", thighWidthCm);
        if (riseCm != null) values.put("riseCm", riseCm);
        return values;
    }
}
