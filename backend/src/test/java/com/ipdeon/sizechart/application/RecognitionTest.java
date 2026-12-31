package com.ipdeon.sizechart.application;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ipdeon.image.application.ImageValidator;
import com.ipdeon.sizechart.domain.Chart;
import com.ipdeon.sizechart.domain.OptionResolver.Answer;

import static com.ipdeon.wardrobe.domain.Category.BOTTOM;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecognitionTest {
    private final ChartReader reader = mock(ChartReader.class);
    private final DailyQuota quota = new DailyQuota();
    private final SizeChartRecognitionService service = new SizeChartRecognitionService(reader, quota);
    private final byte[] png = image(800, "png");

    RecognitionTest() {
        when(reader.configured()).thenReturn(true);
        when(reader.read(any())).thenReturn(new Chart(List.of(List.of("사이즈", "허리", "총장"),
                List.of("M", "32(밴딩 최대45)", "100"), List.of("L", "91/96", "102"))));
        when(reader.ask(any())).thenReturn(List.of());
    }

    static byte[] image(int width, String type) {
        try {
            var output = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(width, 10, BufferedImage.TYPE_INT_RGB), type, output);
            return output.toByteArray();
        } catch (Exception e) { throw new AssertionError(e); }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"I01,800,png,false", "I02,799,jpeg,true"})
    void width(String id, int width, String format, boolean warning) {
        var result = service.recognize(1, BOTTOM, image(width, format), "image/" + format);
        assertThat(result.warnings().stream().anyMatch(w -> w.contains("800px"))).isEqualTo(warning);
    }

    @Test void I04() {
        assertThatThrownBy(() -> service.recognize(1, BOTTOM, new byte[8], "image/png"))
                .isInstanceOf(ImageValidator.UnsupportedImage.class);
        verifyNoInteractions(reader);
    }

    @Test void I06() {
        assertThatThrownBy(() -> service.recognize(1, BOTTOM, png, "image/jpeg"))
                .isInstanceOf(ImageValidator.UnsupportedImage.class);
        verifyNoInteractions(reader);
    }

    @Test void G07() {
        when(reader.configured()).thenReturn(false);
        assertThatThrownBy(() -> recognize()).isInstanceOf(ChartReader.Unavailable.class);
        verify(reader, never()).read(any());
        for (int i = 0; i < 20; i++) quota.reserve(1);
    }

    private com.ipdeon.sizechart.domain.SizeChartNormalizer.Draft recognize() {
        return service.recognize(1, BOTTOM, png, "image/png");
    }

    @Test void Q01() {
        when(reader.read(any())).thenReturn(new Chart(List.of(List.of("사이즈", "허리"), List.of("M", "32~45"))));
        recognize();
        verify(reader, never()).ask(any());
    }

    @Test void Q02() {
        when(reader.ask(any())).thenReturn(List.of(new Answer(1, 1, "범위", List.of("하한", "상한"), "밴딩 최대"),
                new Answer(2, 1, "보류", List.of(), "")));
        var sizes = recognize().sizes();
        verify(reader).ask(argThat(a -> a.targets().size() == 2));
        assertThat(sizes.getFirst().measurements()).containsKeys("waistMinCm", "waistMaxCm");
        assertThat(sizes.getLast().review()).contains("허리 91/96");
    }

    @Test void Q03() {
        when(reader.ask(any())).thenReturn(List.of(
                new Answer(1, 2, "범위", List.of("하한", "상한"), "100"),
                new Answer(1, 1, "범위", List.of("하한", "상한"), "밴딩 최대99"),
                new Answer(2, 1, "기장", List.of("91", "96"), "91/96")));
        assertThat(recognize().sizes()).allSatisfy(s -> assertThat(s.measurements()).containsOnlyKeys("lengthCm"));
    }

    @Test void Q04() {
        when(reader.ask(any())).thenThrow(new ChartReader.TimedOut());
        assertThat(recognize().sizes()).allSatisfy(s -> {
            assertThat(s.review()).isNotEmpty();
            assertThat(s.measurements()).containsOnlyKeys("lengthCm");
        });
    }

    @Test void S03() {
        for (int i = 0; i < 20; i++) recognize();
        assertThatThrownBy(this::recognize).isInstanceOf(DailyQuota.Exceeded.class);
        verify(reader, times(20)).read(any());
        verify(reader, times(20)).ask(any());
    }

    @Test void S04() {
        var accepted = IntStream.range(0, 60).parallel().filter(i -> {
            try { quota.reserve(i % 2); return true; }
            catch (DailyQuota.Exceeded e) { return false; }
        }).toArray();
        assertThat(accepted).hasSize(40);
        assertThat(IntStream.of(accepted).filter(i -> i % 2 == 0).count()).isEqualTo(20);
    }

    @Test void S05() {
        var clock = mock(Clock.class);
        when(clock.withZone(ZoneId.of("Asia/Seoul"))).thenReturn(clock);
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T14:59:59Z"));
        var daily = new DailyQuota(clock);
        for (int i = 0; i < 20; i++) daily.reserve(1);
        assertThatThrownBy(() -> daily.reserve(1)).isInstanceOf(DailyQuota.Exceeded.class);
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T15:00:00Z"));
        daily.reserve(1);
    }
}
