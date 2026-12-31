package com.ipdeon.comparison.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

public final class SimilarityCalculator {
    private SimilarityCalculator() {}

    public record Score(BigDecimal total, int count) implements Comparable<Score> {
        public BigDecimal displayCm() {
            return total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        }

        @Override
        public int compareTo(Score other) {
            // Compare exact fractions even for recurring decimals.
            return total.multiply(BigDecimal.valueOf(other.count))
                    .compareTo(other.total.multiply(BigDecimal.valueOf(count)));
        }
    }

    public static Score calculate(Collection<BigDecimal> differences, BigDecimal waistDifference) {
        int count = differences.size();
        var sum = differences.stream().map(BigDecimal::abs).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (waistDifference != null) {
            sum = sum.add(waistDifference);
            count++;
        }
        return count == 0 ? null : new Score(sum, count);
    }
}
