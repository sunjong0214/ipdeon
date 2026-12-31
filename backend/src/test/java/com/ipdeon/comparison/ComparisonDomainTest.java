package com.ipdeon.comparison;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ipdeon.comparison.domain.ComparisonRanker;
import com.ipdeon.comparison.domain.MeasurementComparator;
import com.ipdeon.comparison.domain.MeasurementComparator.Result;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurement;

import static org.assertj.core.api.Assertions.*;

class ComparisonDomainTest {
    static Map<String, BigDecimal> cm(String data) {
        var values = new HashMap<String, BigDecimal>();
        for (String pair : data.split(" ")) {
            String[] parts = pair.split("=");
            values.put(parts[0] + "Cm", new BigDecimal(parts[1]));
        }
        return values;
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "V01,BOTTOM,waistMin=32 waistMax=45,true",
            "V02,BOTTOM,waistMin=0.1 waistMax=300.0,true",
            "V03,BOTTOM,waistMin=45 waistMax=32,false",
            "V04,BOTTOM,waistMin=32,false",
            "V05,BOTTOM,waistMin=0 waistMax=45,false",
            "V06,BOTTOM,waistMin=32.55 waistMax=45,false",
            "V07,BOTTOM,waistMin=32 waistMax=45 waistWidth=38,false",
            "V08,TOP,waistMin=32 waistMax=45,false"
    })
    void validation(String id, Category category, String input, boolean valid) {
        if (valid) assertThat(Measurement.from(category, cm(input)).values()).isEqualTo(cm(input));
        else assertThatThrownBy(() -> Measurement.from(category, cm(input))).isInstanceOf(InvalidClothing.class);
        if (id.equals("V04")) assertThatThrownBy(() -> Measurement.from(category, cm("waistMax=45")))
                .isInstanceOf(InvalidClothing.class);
        if (id.equals("V05")) assertThatThrownBy(() -> Measurement.from(category, cm("waistMin=32 waistMax=300.1")))
                .isInstanceOf(InvalidClothing.class);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "S01,length=100,length=102,2,1,2",
            "S02,length=100,length=98,-2,1,2",
            "S03,length=100,length=100,0,1,0",
            "S04,length=100 hemWidth=21,length=102 hemWidth=20,2,2,1.5",
            "S05,length=100 hemWidth=21,length=102,2,1,2",
            "S06,chestWidth=54,length=102,,0,"
    })
    void singles(String id, String own, String product, String length, int count, String mean) {
        var result = MeasurementComparator.compare(cm(own), cm(product));
        assertThat(result.differences()).hasSize(count);
        if (count == 0) {
            assertThat(result.score()).isNull();
            return;
        }
        assertThat(result.differences().get("lengthCm")).isEqualByComparingTo(length);
        assertThat(result.score().displayCm()).isEqualByComparingTo(mean);
        assertThat(result.score().count()).isEqualTo(count);
    }

    private static Map<String, BigDecimal> waist(String text) {
        var ends = text.split("~");
        return cm(ends.length == 1 ? "waistWidth=" + text : "waistMin=" + ends[0] + " waistMax=" + ends[1]);
    }

    private static Result compare(String own, String product, String lengthDiff) {
        var left = waist(own);
        var right = waist(product);
        if (lengthDiff != null) {
            left.put("lengthCm", BigDecimal.TEN);
            right.put("lengthCm", BigDecimal.TEN.add(new BigDecimal(lengthDiff)));
        }
        return MeasurementComparator.compare(left, right);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "B01,38,32~45,2,INCLUDED,0,,2",
            "B02,32~45,38,2,INCLUDED,0,,2",
            "B03,32,32~45,,INCLUDED,0,,",
            "B04,45,32~45,,INCLUDED,0,,",
            "B05,38,40~48,,OUTSIDE,2,,",
            "B06,32~45,48,,OUTSIDE,3,,",
            "B07,32~44,33~45,3,OVERLAP,0,1,2",
            "B08,32~40,40~48,,TOUCHING,0,8,8",
            "B09,32~44,46~50,,OUTSIDE,2,10,10",
            "B10,32~44,32~44,,OVERLAP,0,0,0"
    })
    void ranges(String id, String own, String product, String lengthDiff, String status, String gap,
                String waistDiff, String mean) {
        var result = compare(own, product, lengthDiff);
        assertThat(result.range().status().name()).isEqualTo(status);
        assertThat(result.range().gapCm()).isEqualByComparingTo(gap);
        assertThat(result.differences()).doesNotContainKeys("waistMinCm", "waistMaxCm");
        if (waistDiff == null) assertThat(result.range().waistDifferenceCm()).isNull();
        else assertThat(result.range().waistDifferenceCm()).isEqualByComparingTo(waistDiff);
        if (mean == null) assertThat(result.score()).isNull();
        else {
            assertThat(result.score().displayCm()).isEqualByComparingTo(mean);
            assertThat(result.score().count()).isEqualTo((waistDiff == null ? 0 : 1) + (lengthDiff == null ? 0 : 1));
        }
    }

    private List<Result> best(Result... inputs) {
        return ComparisonRanker.best(List.of(inputs), Function.identity());
    }

    @Test void P01_normalAndIncludedCompeteOnScore() {
        var exact = compare("38", "38", null);
        var included = compare("38", "32~45", "1");
        assertThat(best(included, exact)).containsExactly(exact);
        assertThat(best(exact, compare("38", "32~45", "0"))).hasSize(2);
    }

    @Test void P02_overlapBeforeTouch() {
        var overlap = compare("32~40", "38~60", null);
        assertThat(best(compare("32~40", "40~41", null), overlap)).containsExactly(overlap);
    }

    @Test void P03_touchBeforeOutside() {
        var touch = compare("32~40", "40~60", null);
        assertThat(best(compare("32~40", "41~42", null), touch)).containsExactly(touch);
    }
}
