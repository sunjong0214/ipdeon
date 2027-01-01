package com.ipdeon.comparison.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.comparison.domain.ComparisonRanker;
import com.ipdeon.comparison.domain.MeasurementComparator;
import com.ipdeon.comparison.domain.RangeMatcher;
import com.ipdeon.savedproduct.application.ProductQueryService;
import com.ipdeon.savedproduct.domain.ProductSize;
import com.ipdeon.wardrobe.application.ClothingDetail;
import com.ipdeon.wardrobe.application.ClothingQueryService;
import com.ipdeon.wardrobe.application.ClothingSummary;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurement;

@Service
public class ComparisonService {
    private final ClothingQueryService clothes;
    private final ProductQueryService products;

    public ComparisonService(ClothingQueryService clothes, ProductQueryService products) {
        this.clothes = clothes;
        this.products = products;
    }

    public enum Mode { AUTO, REFERENCE }
    public enum Status { NO_INPUT, NO_CLOTHES, NO_COMMON_MEASUREMENTS, RANGE_ONLY, MATCHED }
    public record Comparison(Category category, Mode mode, List<SizeResult> results, List<Integer> recommendedIndexes) {}
    public record SizeResult(int sizeIndex, Long sizeId, String sizeLabel, Map<String, BigDecimal> measurements,
                             Status status, List<Match> matches, List<RangeNotice> rangeNotices) {}
    public record Match(ClothingSummary clothing, Map<String, BigDecimal> differences, int comparedCount,
                        BigDecimal meanDifferenceCm, RangeMatcher.Check waistRange) {}
    public record RangeNotice(ClothingSummary clothing, RangeMatcher.Check waistRange) {}

    private record Candidate(ClothingSummary clothing, MeasurementComparator.Result result) {
        Match match() {
            var score = result.score();
            return new Match(clothing, result.differences(), score.count(), score.displayCm(), result.range());
        }
    }

    private record InputSize(Long id, String label, Measurement measurements) {}
    private record RankedSize(int index, MeasurementComparator.Result result) {}

    @Transactional(readOnly = true)
    public Comparison compare(long memberId, Category category, List<ProductSize> sizes, Long referenceId) {
        ProductSize.requireUniqueLabels(sizes);
        var inputs = sizes.stream().map(s -> new InputSize(null, s.label(), s.measurements())).toList();
        return calculate(memberId, category, inputs, referenceId);
    }

    @Transactional(readOnly = true)
    public Comparison compareSaved(long memberId, long productId, Long referenceId) {
        var product = products.detail(memberId, productId);
        var inputs = product.sizes().stream().map(s -> new InputSize(s.id(), s.label(), s.measurements())).toList();
        return calculate(memberId, product.category(), inputs, referenceId);
    }

    private Comparison calculate(long memberId, Category category, List<InputSize> sizes, Long referenceId) {
        var mode = referenceId == null ? Mode.AUTO : Mode.REFERENCE;
        var items = referenceId == null ? clothes.list(memberId, category)
                : List.of(reference(memberId, category, referenceId));
        var results = new ArrayList<SizeResult>();
        var ranked = new ArrayList<RankedSize>();
        for (var size : sizes) {
            int index = results.size();
            var values = size.measurements().values();
            var candidates = values.isEmpty() ? List.<Candidate>of() : items.stream()
                    .map(item -> new Candidate(item, MeasurementComparator.compare(item.measurements(), values)))
                    .toList();
            var winners = ComparisonRanker.best(candidates, Candidate::result);
            var matches = winners.stream().map(Candidate::match).toList();
            var notices = candidates.stream()
                    .filter(c -> c.result().range() != null && (c.result().score() == null ||
                            c.result().range().status() == RangeMatcher.Status.OUTSIDE && !winners.contains(c)))
                    .map(c -> new RangeNotice(c.clothing(), c.result().range())).toList();
            Status status;
            if (values.isEmpty()) status = Status.NO_INPUT;
            else if (items.isEmpty()) status = Status.NO_CLOTHES;
            else if (!matches.isEmpty()) status = Status.MATCHED;
            else if (!notices.isEmpty()) status = Status.RANGE_ONLY;
            else status = Status.NO_COMMON_MEASUREMENTS;
            results.add(new SizeResult(index, size.id(), size.label(), values, status, matches, notices));
            if (mode == Mode.REFERENCE && !winners.isEmpty()) {
                ranked.add(new RankedSize(index, winners.getFirst().result()));
            }
        }
        var recommended = ComparisonRanker.best(ranked, RankedSize::result).stream().map(RankedSize::index).toList();
        return new Comparison(category, mode, results, recommended);
    }

    private ClothingSummary reference(long memberId, Category category, long id) {
        var detail = clothes.detail(memberId, id);
        var item = detail.clothing();
        if (item.category() != category) {
            throw new InvalidClothing("referenceClothingId", "같은 대분류의 옷을 선택해 주세요.");
        }
        return new ClothingSummary(id, item.name(), category, item.sizeLabel(), item.fitStatus(),
                ClothingDetail.imageUrl(id, detail.hasImage()), item.measurements().values());
    }
}
