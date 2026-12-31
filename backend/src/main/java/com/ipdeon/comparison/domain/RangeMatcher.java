package com.ipdeon.comparison.domain;

import java.math.BigDecimal;
import java.util.Map;

public final class RangeMatcher {
    private RangeMatcher() {}

    public enum Status { INCLUDED, OVERLAP, TOUCHING, OUTSIDE }

    // Only two band ranges contribute a waist distance to the average.
    public record Check(Status status, BigDecimal gapCm, BigDecimal waistDifferenceCm) {}

    public static Check check(Map<String, BigDecimal> own, Map<String, BigDecimal> product) {
        boolean ownBand = own.containsKey("waistMinCm");
        boolean productBand = product.containsKey("waistMinCm");
        if (!ownBand && !productBand) return null;
        if (!ownBand || !productBand) {
            var range = ownBand ? own : product;
            var single = (ownBand ? product : own).get("waistWidthCm");
            if (single == null) return null;
            var gap = range.get("waistMinCm").subtract(single)
                    .max(single.subtract(range.get("waistMaxCm"))).max(BigDecimal.ZERO);
            return new Check(gap.signum() == 0 ? Status.INCLUDED : Status.OUTSIDE, gap, null);
        }
        var a = own.get("waistMinCm");
        var b = own.get("waistMaxCm");
        var c = product.get("waistMinCm");
        var d = product.get("waistMaxCm");
        var gap = a.max(c).subtract(b.min(d));
        var status = gap.signum() > 0 ? Status.OUTSIDE : gap.signum() == 0 ? Status.TOUCHING : Status.OVERLAP;
        var difference = a.subtract(c).abs().add(b.subtract(d).abs()).divide(BigDecimal.TWO);
        return new Check(status, gap.max(BigDecimal.ZERO), difference);
    }
}
