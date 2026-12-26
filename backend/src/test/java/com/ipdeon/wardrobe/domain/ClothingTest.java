package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClothingTest {
    @ParameterizedTest
    @ValueSource(strings = {"0.1", "300.0", "54.5"})
    void keepsExactMeasurement(String input) {
        var values = Map.of("chestWidthCm", new BigDecimal(input));
        assertThat(new Measurements(values).values()).isEqualTo(values);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "300.1", "54.55"})
    void rejectsInvalidValuesBeforeRounding(String input) {
        assertThatThrownBy(() -> new Measurements(Map.of("chestWidthCm", new BigDecimal(input))))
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

    private Clothing top(String name, String brand, String sizeLabel, String url) {
        return new Clothing(name, Category.TOP, brand, sizeLabel, url, new Measurements(Map.of()), FitStatus.UNRATED, null);
    }
}
