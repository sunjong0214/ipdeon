package com.ipdeon.wardrobe.infrastructure;

import java.util.Map;

import com.ipdeon.wardrobe.domain.BottomMeasurement;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Measurement;
import com.ipdeon.wardrobe.domain.TopMeasurement;

final class MeasurementMapper {
    private MeasurementMapper() {
    }

    static MeasurementEmbeddable toEntity(Measurement measurement) {
        return switch (measurement) {
            case TopMeasurement m -> new MeasurementEmbeddable(m.lengthCm(), m.hemWidthCm(),
                    m.shoulderWidthCm(), m.chestWidthCm(), m.sleeveLengthCm(), m.armholeCm(),
                    null, null, null, null);
            case BottomMeasurement m -> new MeasurementEmbeddable(m.lengthCm(), m.hemWidthCm(),
                    null, null, null, null, m.waistWidthCm(), m.hipWidthCm(), m.thighWidthCm(), m.riseCm());
        };
    }

    static Measurement toDomain(Category category, MeasurementEmbeddable m) {
        // 모든 컬럼이 NULL이면 Hibernate가 임베디드 값 자체를 null로 복원할 수 있다.
        if (m == null) return Measurement.from(category, Map.of());
        return switch (category) {
            case TOP -> new TopMeasurement(m.lengthCm(), m.hemWidthCm(), m.shoulderWidthCm(),
                    m.chestWidthCm(), m.sleeveLengthCm(), m.armholeCm());
            case BOTTOM -> new BottomMeasurement(m.lengthCm(), m.hemWidthCm(), m.waistWidthCm(),
                    m.hipWidthCm(), m.thighWidthCm(), m.riseCm());
        };
    }
}
