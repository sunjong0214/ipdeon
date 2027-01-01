package com.ipdeon.savedproduct.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ipdeon.savedproduct.domain.Product;
import com.ipdeon.savedproduct.domain.ProductSize;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.ClothingChanges.Field;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurement;

public record ProductChanges(Field<String> name, Field<Category> category, Field<String> brand, Field<String> url,
                             Field<Integer> price, List<SizeChange> sizes, List<Long> deletedSizeIds) {
    public record SizeChange(Long id, Field<String> label, Map<String, BigDecimal> measurements) {}

    record Plan(Product product, Set<Long> removed, Map<Long, ProductSize> changed, List<ProductSize> added) {
        boolean sizesChanged() {
            return !removed.isEmpty() || !changed.isEmpty() || !added.isEmpty();
        }
    }

    Plan apply(ProductQueryRepository.Detail current) {
        var target = category.or(current.category());
        if (target == null) throw new InvalidClothing("category", "상의 또는 하의를 선택해 주세요.");
        var removed = new HashSet<>(deletedSizeIds);
        if (removed.size() != deletedSizeIds.size()) throw duplicateId();
        var indexes = new HashMap<Long, Integer>();
        for (int i = 0; i < sizes.size(); i++) {
            Long id = sizes.get(i).id();
            if (id != null && (removed.contains(id) || indexes.put(id, i) != null)) throw duplicateId();
        }
        var ids = new HashSet<Long>();
        current.sizes().forEach(size -> ids.add(size.id()));
        if (!ids.containsAll(removed) || !ids.containsAll(indexes.keySet())) throw new ProductService.NotFound();

        var changed = new LinkedHashMap<Long, ProductSize>();
        var added = new ArrayList<ProductSize>();
        var result = new ArrayList<ProductSize>();
        var sources = new ArrayList<Integer>();
        for (var size : current.sizes()) {
            if (removed.contains(size.id())) continue;
            var index = indexes.get(size.id());
            var original = new ProductSize(size.label(), size.measurements());
            var next = merge(target, original, index);
            if (!original.equals(next)) changed.put(size.id(), next);
            result.add(next);
            sources.add(index);
        }
        for (int i = 0; i < sizes.size(); i++) {
            if (sizes.get(i).id() != null) continue;
            var next = merge(target, null, i);
            added.add(next);
            result.add(next);
            sources.add(i);
        }

        try {
            var next = new Product(name.or(current.name()), target, brand.or(current.brand()), url.or(current.productUrl()),
                    price.or(current.price()), result);
            return new Plan(next, removed, changed, added);
        } catch (ProductSize.Conflict conflict) {
            // 오류 경로는 최종 등록 순서가 아니라 PATCH에 담긴 행의 위치를 가리킨다.
            var source = sources.get(conflict.index());
            if (source == null || !sizes.get(source).label().present()) source = sources.get(conflict.first());
            throw new ProductSize.Conflict(source == null ? 0 : source);
        }
    }

    private ProductSize merge(Category target, ProductSize old, Integer index) {
        if (index == null && old.measurements().category() == target) return old;
        String label = old == null ? null : old.label();
        var parts = new LinkedHashMap<String, BigDecimal>();
        if (old != null && old.measurements().category() == target) parts.putAll(old.measurements().values());
        try {
            if (index != null) {
                var change = sizes.get(index);
                label = change.label().or(label);
                change.measurements().forEach((part, value) -> {
                    target.requirePart(part);
                    if (value == null) parts.remove(part);
                    else {
                        Measurement.validate(part, value);
                        parts.put(part, value.setScale(1));
                    }
                });
            }
            return new ProductSize(label, Measurement.from(target, parts));
        } catch (InvalidClothing invalid) {
            throw new InvalidClothing("sizes[" + index + "]." + invalid.field(), invalid.getMessage());
        }
    }

    private InvalidClothing duplicateId() {
        return new InvalidClothing("sizes", "같은 사이즈를 두 번 변경할 수 없어요.");
    }
}
