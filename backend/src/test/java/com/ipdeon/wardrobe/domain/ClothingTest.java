package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ipdeon.wardrobe.domain.ClothingChanges.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClothingTest {
    @ParameterizedTest
    @ValueSource(strings = {"0.1", "300.0", "54.5"})
    void keepsExactMeasurement(String input) {
        var values = Map.of("chestWidthCm", new BigDecimal(input));
        assertThat(Measurement.from(Category.TOP, values).values()).isEqualTo(values);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "300.1", "54.55"})
    void rejectsInvalidValuesBeforeRounding(String input) {
        assertThatThrownBy(() -> Measurement.from(Category.TOP, Map.of("chestWidthCm", new BigDecimal(input))))
                .isInstanceOfSatisfying(InvalidClothing.class,
                        error -> assertThat(error.field()).isEqualTo("measurements.chestWidthCm"));
    }

    @Test
    void enforcesTextLimitsAndDistinguishesFreeFromMissingSize() {
        String url = "https://example.org/";
        String longestUrl = url + "a".repeat(2048 - url.length());
        var clothing = top("옷".repeat(100), "가".repeat(100), "M".repeat(30), longestUrl);
        assertThat(clothing.productUrl()).isEqualTo(longestUrl);
        assertThat(top("옷", null, "  ", null).sizeLabel()).isNull();
        assertThat(top("옷", null, "Free", "http://example.org").sizeLabel()).isEqualTo("Free");
        assertThatThrownBy(() -> top("옷".repeat(101), null, null, null)).isInstanceOf(InvalidClothing.class);
        assertThatThrownBy(() -> top("옷", "가".repeat(101), null, null)).isInstanceOf(InvalidClothing.class);
        assertThatThrownBy(() -> top("옷", null, "M".repeat(31), null)).isInstanceOf(InvalidClothing.class);
        assertThatThrownBy(() -> top("옷", null, null, longestUrl + "a")).isInstanceOf(InvalidClothing.class);
    }

    @Test
    void switchingCategoryDropsSharedMeasurementsAndKeepsLabel() {
        var current = new Clothing("회색 출근 니트", Category.TOP, "입던", "M", null,
                new TopMeasurement(BigDecimal.valueOf(66), BigDecimal.valueOf(50), null, null, null, null),
                FitStatus.DISLIKE, DissatisfactionReason.TOO_BIG);
        var changes = new ClothingChanges(omitted(), new Field<>(true, Category.BOTTOM), omitted(), omitted(),
                omitted(), Map.of("waistWidthCm", BigDecimal.valueOf(39)), omitted(), omitted());
        var updated = current.change(changes);
        assertThat(updated.measurements()).isEqualTo(
                new BottomMeasurement(null, null, BigDecimal.valueOf(39), null, null, null));
        assertThat(updated.sizeLabel()).isEqualTo("M");
        assertThat(updated.dissatisfactionReason()).isEqualTo(DissatisfactionReason.TOO_BIG);
    }

    @Test
    void changingFitClearsOldReasonButRejectsExplicitConflict() {
        var current = new Clothing("니트", Category.TOP, null, null, null,
                Measurement.from(Category.TOP, Map.of()), FitStatus.DISLIKE, DissatisfactionReason.TOO_BIG);
        var like = new Field<>(true, FitStatus.LIKE);
        var changes = new ClothingChanges(omitted(), omitted(), omitted(), omitted(), omitted(), Map.of(), like, omitted());
        assertThat(current.change(changes).dissatisfactionReason()).isNull();
        var conflict = new ClothingChanges(omitted(), omitted(), omitted(), omitted(), omitted(), Map.of(), like,
                new Field<>(true, DissatisfactionReason.TOO_BIG));
        assertThatThrownBy(() -> current.change(conflict)).isInstanceOfSatisfying(InvalidClothing.class,
                error -> assertThat(error.field()).isEqualTo("dissatisfactionReason"));
    }

    private static <T> Field<T> omitted() {
        return new Field<>(false, null);
    }

    private Clothing top(String name, String brand, String sizeLabel, String url) {
        return new Clothing(name, Category.TOP, brand, sizeLabel, url, Measurement.from(Category.TOP, Map.of()), FitStatus.UNRATED, null);
    }
}
