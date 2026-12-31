package com.ipdeon.wardrobe.infrastructure;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Measurement;

final class MeasurementMapper {
    private MeasurementMapper() {
    }

    // Only default single values are exposed by the current API.
    private enum Part {
        LENGTH("lengthCm", "LENGTH", null),
        HEM("hemWidthCm", "FLAT", null),
        SHOULDER("shoulderWidthCm", "WIDTH", Category.TOP),
        CHEST("chestWidthCm", "FLAT", Category.TOP),
        SLEEVE("sleeveLengthCm", "LENGTH", Category.TOP),
        ARMHOLE("armholeCm", "LENGTH", Category.TOP),
        WAIST("waistWidthCm", "FLAT", Category.BOTTOM),
        HIP("hipWidthCm", "FLAT", Category.BOTTOM),
        THIGH("thighWidthCm", "FLAT", Category.BOTTOM),
        RISE("riseCm", "LENGTH", Category.BOTTOM);

        final String field;
        final String method;
        final Category category;

        Part(String field, String method, Category category) {
            this.field = field;
            this.method = method;
            this.category = category;
        }

        boolean appliesTo(Category category) {
            return this.category == null || this.category == category;
        }

        boolean matches(ClothingMeasurementEntity row) {
            return row.isDefaultValue(name(), method);
        }

        ClothingMeasurementEntity find(List<ClothingMeasurementEntity> rows) {
            for (var row : rows) {
                if (matches(row)) return row;
            }
            return null;
        }
    }

    static Measurement toDomain(Category category, List<ClothingMeasurementEntity> rows) {
        var values = new HashMap<String, BigDecimal>();
        for (var part : Part.values()) {
            if (!part.appliesTo(category)) continue;
            var row = part.find(rows);
            if (row != null) values.put(part.field, row.valueCm());
        }
        return Measurement.from(category, values);
    }

    static boolean sync(ClothingEntity owner, List<ClothingMeasurementEntity> rows,
                        Measurement next, boolean categoryChanged) {
        var values = next.values();
        // Shared rows are reconciled below, avoiding a delete/insert collision on the unique key.
        boolean changed = categoryChanged && rows.removeIf(row -> !Part.LENGTH.matches(row) && !Part.HEM.matches(row));
        for (var part : Part.values()) {
            if (!part.appliesTo(next.category())) continue;
            var row = part.find(rows);
            var value = values.get(part.field);
            if (value == null) {
                if (row != null) changed |= rows.remove(row);
            } else if (row == null) {
                rows.add(new ClothingMeasurementEntity(owner, part.name(), part.method, value));
                changed = true;
            } else {
                changed |= row.changeTo(value);
            }
        }
        return changed;
    }
}
