package com.ipdeon.sizechart.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ipdeon.wardrobe.domain.Category;

import static org.assertj.core.api.Assertions.assertThat;

class SizeChartNormalizerTest {
    private final SizeChartNormalizer normalizer = new SizeChartNormalizer();
    private final OptionResolver resolver = new OptionResolver();

    private SizeChartNormalizer.Draft draft(Category category, String input) {
        var chart = new Chart(Arrays.stream(input.split(";")).map(row -> List.of(row.split("\\|", -1))).toList());
        return normalizer.draft(resolver.analyze(normalizer.orient(chart, category)), category, 800);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ':', value = {
            "N01:TOP:사이즈|① 가슴 단면;M|51:chestWidthCm:51",
            "N02:BOTTOM:사이즈|힙|총기장;M|48|98:hipWidthCm:48",
            "N03:TOP:사이즈|암홈;M|22:armholeCm:22",
            "N05:BOTTOM:사이즈|총장;M|68.6cm(27in):lengthCm:68.6",
            "N08:TOP:사이즈|M|L;소매길이|59|60:sleeveLengthCm:59",
            "O03:BOTTOM:사이즈|허리;M|32~45:waistMaxCm:45"
    })
    void measurement(String id, Category category, String input, String key, String value) {
        var sizes = draft(category, input).sizes();
        assertThat(sizes.getFirst().measurements().get(key)).isEqualByComparingTo(value);
        if (id.equals("N02")) assertThat(sizes.getFirst().measurements().get("lengthCm")).isEqualByComparingTo("98");
        if (id.equals("N08")) assertThat(sizes.getLast().sizeLabel()).isEqualTo("L");
        if (id.equals("O03")) assertThat(sizes.getFirst().measurements().get("waistMinCm")).isEqualByComparingTo("32");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ':', value = {
            "N04:사이즈|허리둘레;M|80",
            "N06:사이즈(inch)|허리;M|30",
            "O04:사이즈|허리;M|32~",
            "O04:사이즈|허리;M 숏|32~",
            "O05:사이즈|총장(앞/뒤);M|95/99",
            "O06:사이즈|총장;M|롤업 전 99 후 94",
            "O06:사이즈|총장;M|55(하이넥 7)",
            "O10:사이즈|총장;M|91/96",
            "C02:사이즈|총장|총기장;M|99|94",
            "C03:사이즈|숏/기본/롱 총장;M|90/95",
            "C04:사이즈|총장|허리|힙;M|300.1|1.25|-40",
            "C06:사이즈|허리;M|45~32"
    })
    void review(String id, String input) {
        assertThat(draft(Category.BOTTOM, input).sizes()).singleElement().satisfies(size -> {
            assertThat(size.measurements()).isEmpty();
            assertThat(size.review()).isNotEmpty();
        });
    }

    @Test void N07() {
        assertThat(draft(Category.TOP, "사이즈|총장;M|60").warnings()).anyMatch(w -> w.contains("cm") && w.contains("단면"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ':', value = {
            "O01:사이즈|총장 숏|총장 롱;M|98|103:M · 숏:M · 롱:103",
            "O02:사이즈|숏/기본/롱;M|95/100/105:M · 숏:M · 롱:105",
            "O07:사이즈|허리|총장 숏/롱;M|32~45|98/103:M · 숏:M · 롱:103",
            "O08:사이즈|총장;FREE/미디|93;FREE/롱|99:FREE · 미디:FREE · 롱:99",
            "O09:숏/롱|총장;M|93/99:M · 숏:M · 롱:99"
    })
    void choices(String id, String input, String first, String last, String length) {
        var sizes = draft(Category.BOTTOM, input).sizes();
        assertThat(sizes).hasSize(id.equals("O02") ? 3 : 2);
        assertThat(sizes.getFirst().sizeLabel()).isEqualTo(first);
        assertThat(sizes.getLast().sizeLabel()).isEqualTo(last);
        assertThat(sizes.getLast().measurements().get("lengthCm")).isEqualByComparingTo(length);
        if (id.equals("O07")) assertThat(sizes).allSatisfy(s ->
                assertThat(s.measurements()).containsKeys("waistMinCm", "waistMaxCm"));
    }

    @Test void C01() {
        var rows = new ArrayList<List<String>>();
        rows.add(List.of("사이즈", "6.총길이(숏ver)", "7.총길이(기본ver)", "8.총길이(롱ver)"));
        for (String size : List.of("XS", "S", "M", "L", "XL")) rows.add(List.of(size, "90", "95", "100"));
        var sizes = normalizer.draft(resolver.analyze(new Chart(rows)), Category.BOTTOM, 800).sizes();
        assertThat(sizes).hasSize(15).allSatisfy(size -> assertThat(size.measurements()).containsKey("lengthCm"));
        assertThat(sizes).extracting(SizeChartNormalizer.Size::sizeLabel).doesNotHaveDuplicates();
    }

    @Test void C05() {
        var chart = new Chart(List.of(List.of("사이즈", "총장"), List.of("M", "91/96")));
        var answer = new OptionResolver.Answer(1, 1, "기장", List.of("숏", "롱"), "숏/롱");
        var draft = normalizer.draft(resolver.clarify(resolver.analyze(chart), List.of(answer)), Category.BOTTOM, 800);
        assertThat(draft.sizes()).singleElement().satisfies(size -> assertThat(size.measurements()).isEmpty());
    }
}
