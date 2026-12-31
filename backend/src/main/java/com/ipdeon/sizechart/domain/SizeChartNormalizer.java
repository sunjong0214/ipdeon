package com.ipdeon.sizechart.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import com.ipdeon.sizechart.domain.Chart.Position;
import com.ipdeon.sizechart.domain.OptionResolver.Analysis;
import com.ipdeon.sizechart.domain.OptionResolver.Link;
import com.ipdeon.wardrobe.domain.Category;

import static com.ipdeon.sizechart.domain.MeasurementDictionary.*;
import static com.ipdeon.sizechart.domain.SizeChartValidator.*;

public final class SizeChartNormalizer {
    public record Size(String sizeLabel, Map<String, BigDecimal> measurements, List<String> review) {}
    public record Draft(List<Size> sizes, List<String> warnings) {}

    public Chart orient(Chart chart, Category category) {
        var horizontal = chart.grid().getFirst().stream().skip(1).filter(h -> key(h, category) != null).count();
        var vertical = chart.grid().stream().skip(1).filter(r -> key(r.getFirst(), category) != null).count();
        return vertical > horizontal ? chart.transpose() : chart;
    }

    public Draft draft(Analysis analysis, Category category, int width) {
        var chart = analysis.chart();
        var sizes = new ArrayList<Size>();
        for (int r = 1; r < chart.height(); r++) {
            var variants = new LinkedHashSet<String>();
            variants.addAll(rowVariants(chart.row(r)));
            if (variants.isEmpty()) variants.addAll(rowVariants(chart.title()));
            for (int c = 1; c < chart.width(); c++) {
                Link link = analysis.links().get(new Position(r, c));
                if (link != null && link.kind().equals("기장") && key(chart.header(c), category) != null) {
                    variants.addAll(link.labels());
                }
            }
            if (variants.isEmpty()) variants.add("");
            if (sizes.size() + variants.size() > 100) throw new Chart.InvalidChart();
            for (String variant : variants) sizes.add(size(analysis, category, r, variant));
        }
        var warnings = new ArrayList<String>();
        if (width < 800) warnings.add("가로 800px 미만이라 숫자가 틀릴 수 있어요.");
        warnings.add("원본과 대조해 단위가 cm인지, 너비가 단면인지 확인해 주세요.");
        return new Draft(sizes, warnings);
    }

    private Size size(Analysis input, Category category, int r, String variant) {
        var chart = input.chart();
        Map<String, List<Position>> groups = new LinkedHashMap<>();
        var review = new ArrayList<String>();
        var measurements = new LinkedHashMap<String, BigDecimal>();
        for (int c = 1; c < chart.width(); c++) {
            var p = new Position(r, c);
            var link = input.links().get(p);
            String key = key(chart.header(c), category);
            if (key == null) {
                if (!chart.cell(p).isBlank()) review.add(original(chart, p));
                continue;
            }
            if (link != null && link.kind().equals("기장") && !link.labels().contains(variant)) continue;
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(p);
        }
        groups.forEach((key, positions) -> {
            if (positions.size() == 1) {
                var p = positions.getFirst();
                var values = extract(chart, p, key, input.links().get(p), variant);
                if (!values.isEmpty()) {
                    measurements.putAll(values);
                    return;
                }
            }
            positions.forEach(p -> review.add(original(chart, p)));
        });
        String base = baseSize(chart.row(r));
        if (!variant.isEmpty() && columnVariants(chart.row(r)).size() > 1) base = "";
        String label = variant.isEmpty() ? base : base.isEmpty() ? variant : base + " · " + variant;
        return new Size(label, measurements, review);
    }

    private String original(Chart chart, Position p) {
        return chart.header(p.c()) + " " + (chart.cell(p).isBlank() ? "(빈칸)" : chart.cell(p));
    }

    private Map<String, BigDecimal> extract(Chart chart, Position p, String key, Link link, String variant) {
        String raw = compact(chart.cell(p));
        if (otherUnit(chart.title()) || otherUnit(chart.header(p.c())) || otherUnit(chart.row(p.r()))) return Map.of();
        String text;
        if (key.equals("waistWidthCm") && compact(chart.header(p.c())).contains("최대")
                && (link == null || !link.kind().equals("범위"))) return Map.of();
        if (link == null) {
            text = raw.replaceFirst("^\\(밴딩\\)", "").replaceFirst("(?:cm)?(?:\\((?:전체|뒷|옆|뒤|허리)?(?:밴딩|밴드|고무줄)\\))?$", "");
        } else if (link.kind().equals("범위") && key.equals("waistWidthCm")) {
            var min = value(link.numbers().getFirst());
            var max = value(link.numbers().getLast());
            if (min == null || max == null || min.compareTo(max) > 0) return Map.of();
            return Map.of("waistMinCm", min, "waistMaxCm", max);
        } else if (link.kind().equals("단위 병기")) {
            text = link.numbers().getFirst();
        } else if (link.kind().equals("기장")) {
            // A length label can be valid even if this measurement has no upper bound.
            if (raw.endsWith("~") || raw.endsWith("-")) return Map.of();
            text = link.numbers().get(link.labels().indexOf(variant));
        } else return Map.of();
        var number = value(text);
        return number == null ? Map.of() : Map.of(key, number);
    }
}
