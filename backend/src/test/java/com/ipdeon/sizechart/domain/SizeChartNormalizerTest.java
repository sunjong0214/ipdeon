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

    @ParameterizedTest(name = "{0} {2}")
    @CsvSource(delimiter = ':', value = {
            "A01:TOP:어깨 넓이:shoulderWidthCm:44",
            "A02:TOP:가슴 폭:chestWidthCm:51",
            "A03:TOP:팔 기장:sleeveLengthCm:62",
            "A04:TOP:진동 길이:armholeCm:22",
            "A05:TOP:밑단면:hemWidthCm:53",
            "B01:BOTTOM:밑위 너비:riseCm:33.5",
            "B02:BOTTOM:바지 밑위:riseCm:32",
            "B03:BOTTOM:밑위 넓이:riseCm:34",
            "B04:BOTTOM:허리 넓이:waistWidthCm:38",
            "B05:BOTTOM:힙 너비:hipWidthCm:49",
            "B06:BOTTOM:엉덩이 폭:hipWidthCm:50",
            "B07:BOTTOM:허벅지 넓이:thighWidthCm:31",
            "B08:BOTTOM:밑단 넓이:hemWidthCm:24",
            "P01:BOTTOM:밑 위  너 비:riseCm:33",
            "P02:BOTTOM:'밑위\n너비':riseCm:33",
            "P03:BOTTOM:④ 밑위너비:riseCm:33",
            "P04:BOTTOM:밑위 너비(cm):riseCm:33",
            "P05:BOTTOM:밑위 너비(Rise):riseCm:33"
    })
    void alias(String id, Category category, String header, String key, String value) {
        var sizes = draft(category, "사이즈|" + header + ";M|" + value).sizes();
        assertThat(sizes).singleElement().satisfies(size -> {
            assertThat(size.measurements()).containsOnlyKeys(key);
            assertThat(size.measurements().get(key)).isEqualByComparingTo(value);
            assertThat(size.review()).isEmpty();
        });
    }

    @Test void A06() {
        var size = draft(Category.TOP, "사이즈|소매 길이|소매 단면;M|61|8").sizes().getFirst();
        assertThat(size.measurements()).containsOnlyKeys("sleeveLengthCm");
        assertThat(size.measurements().get("sleeveLengthCm")).isEqualByComparingTo("61");
        assertThat(size.review()).containsExactly("소매 단면 8");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ':', value = {
            "X01:BOTTOM:허리 둘레|힙 둘레:80|100",
            "X02:BOTTOM:앞밑위|뒷밑위:28|36",
            "X03:TOP:소매 너비|소매 폭:12|13",
            "X04:BOTTOM:밑위|밑위 너비:30|31",
            "X05:BOTTOM:허리밴딩넓이:14",
            "X06:TOP:밑위 너비:33",
            "X07:TOP:팔기장|소매:65.5|11"
    })
    void ambiguousAliases(String id, Category category, String headers, String values) {
        var size = draft(category, "사이즈|" + headers + ";M|" + values).sizes().getFirst();
        assertThat(size.measurements()).isEmpty();
        String[] labels = headers.split("\\|");
        String[] numbers = values.split("\\|");
        assertThat(size.review()).hasSize(labels.length);
        for (int i = 0; i < labels.length; i++) {
            assertThat(size.review()).contains(labels[i] + " " + numbers[i]);
        }
    }

    @Test void R01() {
        var sizes = draft(Category.BOTTOM, "사이즈|총장 숏/롱|밑위 너비;M|98/103|33").sizes();
        assertThat(sizes).extracting(SizeChartNormalizer.Size::sizeLabel).containsExactly("M · 숏", "M · 롱");
        assertThat(sizes.getFirst().measurements().get("lengthCm")).isEqualByComparingTo("98");
        assertThat(sizes.getLast().measurements().get("lengthCm")).isEqualByComparingTo("103");
        assertThat(sizes).allSatisfy(s -> assertThat(s.measurements().get("riseCm")).isEqualByComparingTo("33"));
    }

    @Test void R02() {
        var fields = draft(Category.BOTTOM, "사이즈|허리 넓이(밴딩);M|32~45").sizes().getFirst().measurements();
        assertThat(fields).containsOnlyKeys("waistMinCm", "waistMaxCm");
        assertThat(fields.get("waistMinCm")).isEqualByComparingTo("32");
        assertThat(fields.get("waistMaxCm")).isEqualByComparingTo("45");
    }

    @Test void R03() {
        var chart = "사이즈명 (cm)|총길이|허리 너비|엉덩이 너비|밑위 너비|허벅지 너비|밑단 너비"
                + ";W28 / L30|105.0|38.5|50.0|33.0|31.0|24.0;W30 / L30|106.0|40.5|52.0|33.5|32.0|25.0"
                + ";W32 / L30|107.0|42.5|54.0|34.0|33.0|26.0;W34 / L30|108.0|44.5|56.0|34.5|34.0|27.0"
                + ";W28 / L32|109.0|38.5|50.0|33.0|31.0|24.0;W30 / L32|110.0|40.5|52.0|33.5|32.0|25.0"
                + ";W32 / L32|111.0|42.5|54.0|34.0|33.0|26.0;W34 / L32|112.0|44.5|56.0|34.5|34.0|27.0";
        var keys = List.of("lengthCm", "waistWidthCm", "hipWidthCm", "riseCm", "thighWidthCm", "hemWidthCm");
        var sizes = draft(Category.BOTTOM, chart).sizes();
        assertThat(sizes).hasSize(8);
        var rows = chart.split(";");
        for (int i = 0; i < sizes.size(); i++) {
            var cells = rows[i + 1].split("\\|");
            var size = sizes.get(i);
            assertThat(size.sizeLabel()).isEqualTo(cells[0]);
            assertThat(size.review()).isEmpty();
            assertThat(size.measurements()).hasSize(keys.size());
            for (int j = 0; j < keys.size(); j++) {
                assertThat(size.measurements().get(keys.get(j))).isEqualByComparingTo(cells[j + 1]);
            }
        }
    }

    @Test void R04() {
        var sizes = draft(Category.BOTTOM, "사이즈|S|M;밑위 너비|32|33").sizes();
        assertThat(sizes).extracting(SizeChartNormalizer.Size::sizeLabel).containsExactly("S", "M");
        assertThat(sizes.getFirst().measurements().get("riseCm")).isEqualByComparingTo("32");
        assertThat(sizes.getLast().measurements().get("riseCm")).isEqualByComparingTo("33");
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
