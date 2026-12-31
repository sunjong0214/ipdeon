package com.ipdeon.sizechart.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import com.ipdeon.sizechart.domain.Chart.Position;
import com.ipdeon.wardrobe.domain.Category;

import static com.ipdeon.sizechart.domain.MeasurementDictionary.*;

public final class OptionResolver {
    private static final String N = "(?:\\d+(?:\\.\\d+)?|\\.\\d+)";
    private static final Pattern NUMBER = Pattern.compile(N);
    private static final String BAND = "(?:\\((?:전체|뒷|옆|뒤|허리)?(?:밴딩|밴드|고무줄)\\))?";
    private static final List<String> BOUNDS = List.of("하한", "상한");

    public record Link(String kind, List<String> labels, List<String> numbers) {}
    public record Answer(int r, int c, String kind, List<String> roles, String evidence) {}
    public record Analysis(Chart chart, Map<Position, Link> links, List<Position> targets) {}

    public Analysis analyze(Chart chart) {
        var links = new LinkedHashMap<Position, Link>();
        var targets = new ArrayList<Position>();
        for (int r = 1; r < chart.height(); r++) {
            for (int c = 1; c < chart.width(); c++) {
                var p = new Position(r, c);
                var raw = compact(chart.cell(p));
                var numbers = NUMBER.matcher(raw).results().map(MatchResult::group).toList();
                if (numbers.isEmpty()) continue;
                var link = classify(chart, p, raw, numbers);
                if (link != null) links.put(p, link);
                else if (numbers.size() > 1) {
                    links.put(p, unknown(numbers));
                    targets.add(p);
                }
            }
        }
        // A single value between two distinct choices may have lost its label.
        for (int r = 1; r < chart.height(); r++) {
            for (int c = 1; c < chart.width(); c++) {
                var p = new Position(r, c);
                if (links.containsKey(p)) continue;
                if (!gap(links.get(new Position(r - 1, c)), links.get(new Position(r + 1, c)))
                        && !gap(links.get(new Position(r, c - 1)), links.get(new Position(r, c + 1)))) continue;
                String raw = compact(chart.cell(p));
                if (raw.matches(N)) {
                    links.put(p, unknown(List.of(raw)));
                    targets.add(p);
                }
            }
        }
        return new Analysis(chart, Map.copyOf(links), List.copyOf(targets));
    }

    private boolean gap(Link before, Link after) {
        return before != null && after != null && before.kind().equals("기장") && after.kind().equals("기장")
                && before.labels().size() == 1 && after.labels().size() == 1 && !before.labels().equals(after.labels());
    }

    private static Link unknown(List<String> numbers) {
        return new Link("확인 필요", Collections.nCopies(numbers.size(), ""), numbers);
    }

    private Link classify(Chart chart, Position p, String raw, List<String> numbers) {
        String header = chart.header(p.c());
        String row = chart.row(p.r());
        var column = columnVariants(header);
        var cell = variants(raw);
        if (raw.matches(N + "cm\\(" + N + "in\\)")) return new Link("단위 병기", List.of("cm", "in"), numbers);
        if (raw.matches(N + "[~-]" + N + "\\(" + N + "cm\\)")) {
            return new Link("범위와 실측", List.of("하한", "상한", "cm"), numbers);
        }
        var compound = compound(row, header, raw, numbers);
        if (compound != null) return compound;
        if (numbers.size() == 2) {
            String context = raw + compact(header);
            if (context.contains("앞") && context.contains("뒤")) {
                return new Link("앞뒤", context.indexOf('앞') < context.indexOf('뒤')
                        ? List.of("앞", "뒤") : List.of("뒤", "앞"), numbers);
            }
            if (context.contains("롤업") && context.contains("전") && context.contains("후")) {
                return new Link("복합 실측", context.indexOf('전') < context.indexOf('후')
                        ? List.of("롤업 전", "롤업 후") : List.of("롤업 후", "롤업 전"), numbers);
            }
            if (context.contains("밴드제외/폴딩")) return new Link("복합 실측", List.of("밴드제외", "폴딩"), numbers);
            if (column.isEmpty() && cell.isEmpty() && (raw.matches(BAND + N + "[~-]" + N + "(?:cm)?" + BAND)
                    || raw.matches(N + "[~-]" + N + "\\((?:일부밴딩|밴딩조절|핀턱)\\)")
                    || raw.matches(N + "\\(최대" + N + "\\)"))) {
                return new Link("범위", BOUNDS, numbers);
            }
        }
        var axes = new ArrayList<List<String>>();
        if (!cell.isEmpty()) axes.add(cell);
        if (!column.isEmpty()) axes.add(column);
        if (!rowVariants(row).isEmpty()) axes.add(rowVariants(row));
        if (!rowVariants(chart.title()).isEmpty()) axes.add(rowVariants(chart.title()));
        if (numbers.size() > 1 && ("lengthCm".equals(key(header, Category.BOTTOM)) || header.contains("총길이"))) {
            for (String axis : List.of(row, chart.title())) {
                if (columnVariants(axis).size() > 1) axes.add(columnVariants(axis));
            }
        }
        if (axes.isEmpty()) return null;
        var labels = axes.getFirst();
        if (labels.stream().distinct().count() != numbers.size() || labels.size() != numbers.size()
                || axes.stream().anyMatch(axis -> !axis.equals(labels))) return unknown(numbers);
        if (numbers.size() == 1 && (raw.matches(N + "(?:cm)?" + BAND) || raw.matches(N + "[~-]"))) return new Link("기장", labels, numbers);
        String stripped = stripVariants(raw.replaceAll("(?<=숏|롱|기본)-(?=\\d)", ""))
                .replaceAll("기장|[():]", "");
        if (!stripped.matches(N + "(?:[,/·~-]" + N + ")*(?:cm)?")) return unknown(numbers);
        return new Link("기장", labels, numbers);
    }

    // These conditions describe one size. Never split them into purchasable options.
    private Link compound(String row, String header, String raw, List<String> numbers) {
        if (numbers.size() < 2) return null;
        String part = bare(header).split("\\(", 2)[0];
        if (raw.matches(N + "\\(소맷?단[:-]?" + N + "[~-]" + N + BAND + "\\)")) {
            return new Link("복합 실측", List.of(part, "소맷단 하한", "소맷단 상한"), numbers);
        }
        if (numbers.size() != 2) return null;
        if (compact(row).matches("상의\\(하의\\)|하의\\(상의\\)") && raw.matches(N + "\\(" + N + "\\)")) {
            var labels = compact(row).replace(")", "").split("\\(");
            return new Link("복합 실측", List.of(labels), numbers);
        }
        var detail = Pattern.compile(N + "\\((하이넥|카라|후드|넥높이|목높이)" + N + "\\)").matcher(raw);
        if (detail.matches()) return new Link("복합 실측", List.of(part, detail.group(1)), numbers);
        for (var pair : List.of(List.of("긴부분", "짧은부분"), List.of("겉", "안"))) {
            if (raw.contains(pair.getFirst()) && raw.contains(pair.getLast())) {
                return new Link("복합 실측", raw.indexOf(pair.getFirst()) < raw.indexOf(pair.getLast())
                        ? pair : pair.reversed(), numbers);
            }
        }
        return null;
    }

    // Only attach ordered roles to the original numbers. A reply never supplies a measurement.
    public Analysis clarify(Analysis input, List<Answer> answers) {
        Map<Position, Link> links = new LinkedHashMap<>(input.links());
        var positions = answers.stream().map(a -> new Position(a.r(), a.c())).toList();
        if (positions.size() != input.targets().size()
                || !new HashSet<>(positions).equals(new HashSet<>(input.targets()))) return input;
        for (var answer : answers) {
            var p = new Position(answer.r(), answer.c());
            var chart = input.chart();
            String quote = answer.evidence();
            if (quote.isBlank() || !(chart.cell(p).contains(quote) || chart.header(p.c()).contains(quote)
                    || chart.row(p.r()).contains(quote))) continue;
            var original = links.get(p);
            var roles = answer.roles();
            if (roles.size() != original.numbers().size()) continue;
            String clue = compact(quote);
            boolean valid = switch (answer.kind()) {
                case "범위" -> roles.equals(BOUNDS) && explicitBounds(chart, p, clue);
                case "기장" -> roles.equals(variants(clue)) && roles.stream().distinct().count() == roles.size()
                        && roles.stream().allMatch(clue::contains)
                        && compact(chart.cell(p)).matches(N + "(?:[/,·-]" + N + ")*");
                case "앞뒤" -> roles.equals(List.of("앞", "뒤")) && clue.matches(".*앞[/·,]뒤.*");
                case "복합 실측" -> roles.equals(List.of("롤업 전", "롤업 후")) && clue.matches(".*롤업전[/·,]후.*");
                default -> false;
            };
            if (valid) links.put(p, new Link(answer.kind(), roles, original.numbers()));
        }
        return new Analysis(input.chart(), Map.copyOf(links), List.of());
    }

    private boolean explicitBounds(Chart chart, Position p, String clue) {
        String raw = compact(chart.cell(p));
        String header = compact(chart.header(p.c()));
        if (header.contains(clue) && clue.contains("최대") && header.contains("(밴딩최대)")) {
            return raw.matches(N + "\\(" + N + "\\)");
        }
        if (!raw.contains(clue)) return false;
        return (clue.contains("최대") || clue.contains("끝"))
                && raw.matches(N + "(?:\\(|/|~)(?:(?:밴딩|늘림)?최대|밴딩끝)" + N + "\\)?")
                || clue.contains("늘렸") && raw.matches(N + "/" + N + "\\(늘렸을때\\)");
    }
}
