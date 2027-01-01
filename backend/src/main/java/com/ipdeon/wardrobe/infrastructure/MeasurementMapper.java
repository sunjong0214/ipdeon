package com.ipdeon.wardrobe.infrastructure;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Measurement;

public final class MeasurementMapper {
    private MeasurementMapper() {
    }

    // Single values use the default measurement condition.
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

    public record Row(String part, String method, String condition, BigDecimal value, BigDecimal min, BigDecimal max) {}

    public static List<Row> rows(Measurement measurement) {
        var result = new java.util.ArrayList<Row>();
        var values = measurement.values();
        for (var part : Part.values()) {
            var value = values.get(part.field);
            if (value != null) result.add(new Row(part.name(), part.method, "DEFAULT", value, null, null));
        }
        if (values.containsKey("waistMinCm")) {
            result.add(new Row(Part.WAIST.name(), Part.WAIST.method, "ELASTIC", null,
                    values.get("waistMinCm"), values.get("waistMaxCm")));
        }
        return result;
    }

    static Measurement toDomain(Category category, List<ClothingMeasurementEntity> rows) {
        return fromRows(category, rows.stream().map(ClothingMeasurementEntity::toRow).toList());
    }

    private static Part supportedPart(Category category, Row row) {
        for (var part : Part.values()) {
            if (!part.appliesTo(category) || !part.name().equals(row.part()) || !part.method.equals(row.method())) continue;
            if ("DEFAULT".equals(row.condition()) && row.value() != null) return part;
            if (part == Part.WAIST && "ELASTIC".equals(row.condition())
                    && row.min() != null && row.max() != null) return part;
        }
        return null;
    }

    public static boolean supports(Category category, Row row) {
        return supportedPart(category, row) != null;
    }

    public static Measurement fromRows(Category category, List<Row> rows) {
        var values = new HashMap<String, BigDecimal>();
        for (var row : rows) {
            var part = supportedPart(category, row);
            if (part == null) continue;
            if ("DEFAULT".equals(row.condition())) {
                values.put(part.field, row.value());
            } else {
                values.put("waistMinCm", row.min());
                values.put("waistMaxCm", row.max());
            }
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
        if (next.category() == Category.BOTTOM) {
            var band = rows.stream().filter(ClothingMeasurementEntity::isElasticWaist).findFirst().orElse(null);
            var min = values.get("waistMinCm");
            var max = values.get("waistMaxCm");
            if (min == null) {
                if (band != null) changed |= rows.remove(band);
            } else if (band == null) {
                rows.add(ClothingMeasurementEntity.elasticWaist(owner, min, max));
                changed = true;
            } else {
                changed |= band.changeRange(min, max);
            }
        }
        return changed;
    }
}
