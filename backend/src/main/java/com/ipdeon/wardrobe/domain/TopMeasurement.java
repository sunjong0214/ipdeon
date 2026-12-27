package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public record TopMeasurement(BigDecimal lengthCm, BigDecimal hemWidthCm,
                             BigDecimal shoulderWidthCm, BigDecimal chestWidthCm,
                             BigDecimal sleeveLengthCm, BigDecimal armholeCm) implements Measurement {
    public TopMeasurement {
        Measurement.validate("lengthCm", lengthCm);
        Measurement.validate("hemWidthCm", hemWidthCm);
        Measurement.validate("shoulderWidthCm", shoulderWidthCm);
        Measurement.validate("chestWidthCm", chestWidthCm);
        Measurement.validate("sleeveLengthCm", sleeveLengthCm);
        Measurement.validate("armholeCm", armholeCm);
    }

    @Override
    public Category category() {
        return Category.TOP;
    }

    @Override
    public Map<String, BigDecimal> values() {
        var values = new LinkedHashMap<String, BigDecimal>();
        if (lengthCm != null) values.put("lengthCm", lengthCm);
        if (hemWidthCm != null) values.put("hemWidthCm", hemWidthCm);
        if (shoulderWidthCm != null) values.put("shoulderWidthCm", shoulderWidthCm);
        if (chestWidthCm != null) values.put("chestWidthCm", chestWidthCm);
        if (sleeveLengthCm != null) values.put("sleeveLengthCm", sleeveLengthCm);
        if (armholeCm != null) values.put("armholeCm", armholeCm);
        return values;
    }
}
