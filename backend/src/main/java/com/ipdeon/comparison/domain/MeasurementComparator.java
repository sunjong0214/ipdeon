package com.ipdeon.comparison.domain;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MeasurementComparator {
    private MeasurementComparator() {}

    public record Result(Map<String, BigDecimal> differences, RangeMatcher.Check range,
                         SimilarityCalculator.Score score) {}

    public static Result compare(Map<String, BigDecimal> own, Map<String, BigDecimal> product) {
        var differences = new LinkedHashMap<String, BigDecimal>();
        product.forEach((key, value) -> {
            if (!key.equals("waistMinCm") && !key.equals("waistMaxCm") && own.containsKey(key)) {
                differences.put(key, value.subtract(own.get(key)));
            }
        });
        var range = RangeMatcher.check(own, product);
        var score = SimilarityCalculator.calculate(differences.values(), range == null ? null : range.waistDifferenceCm());
        return new Result(differences, range, score);
    }
}
