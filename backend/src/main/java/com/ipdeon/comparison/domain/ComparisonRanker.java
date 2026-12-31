package com.ipdeon.comparison.domain;

import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import com.ipdeon.comparison.domain.MeasurementComparator.Result;

public final class ComparisonRanker {
    private ComparisonRanker() {}

    private static int priority(Result result) {
        if (result.range() == null) return 0;
        return switch (result.range().status()) {
            case INCLUDED, OVERLAP -> 0;
            case TOUCHING -> 1;
            case OUTSIDE -> 2;
        };
    }

    public static <T> List<T> best(List<T> candidates, Function<T, Result> result) {
        var ranked = candidates.stream().filter(item -> result.apply(item).score() != null).toList();
        if (ranked.isEmpty()) return List.of();
        var order = Comparator.comparingInt(ComparisonRanker::priority).thenComparing(Result::score);
        var best = ranked.stream().map(result).min(order).orElseThrow();
        return ranked.stream().filter(item -> order.compare(result.apply(item), best) == 0).toList();
    }
}
