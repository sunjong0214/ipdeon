package com.ipdeon.sizechart.infrastructure;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.sizechart.application.ChartReader;
import com.ipdeon.sizechart.domain.Chart;
import com.ipdeon.sizechart.domain.OptionResolver;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GeminiClientTest {
    private final HttpClient http = mock(HttpClient.class);
    private final JsonMapper json = new JsonMapper();
    private final Photo photo = new Photo(new byte[]{1, 2, 3}, "image/webp");
    private GeminiClient client;
    @SuppressWarnings("unchecked")
    private final HttpResponse<byte[]> response = mock(HttpResponse.class);

    @BeforeEach void setup() throws Exception {
        client = new GeminiClient("fake-test-key", json, http);
        when(http.send(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any())).thenReturn(response);
        when(response.statusCode()).thenReturn(200);
    }

    private void output(String finish, String text) {
        var candidate = Map.of("finishReason", finish, "content", Map.of("parts", List.of(Map.of("text", text))));
        when(response.body()).thenReturn(json.writeValueAsBytes(Map.of("candidates", List.of(candidate))));
    }

    @Test void G01() throws Exception {
        output("STOP", "{\"grid\":[[\"사이즈\",\"총장\"],[\"M\",\"90/95\"]],\"evidence\":[]}");
        var chart = client.read(photo);
        assertThat(chart.row(1)).isEqualTo("M");
        output("STOP", "{\"answers\":[]}");
        client.ask(new OptionResolver().analyze(chart));
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(requests.capture(), any());
        var request = requests.getAllValues().getFirst();
        assertThat(request.uri().toString()).endsWith("/gemini-3.1-flash-lite:generateContent");
        assertThat(request.headers().firstValue("x-goog-api-key")).contains("fake-test-key");
        assertThat(body(request)).contains("image/webp", "AQID", "generationConfig").doesNotContain("fake-test-key");
        assertThat(body(requests.getValue())).contains("targets", "90/95").doesNotContain("inlineData");
    }

    private String body(HttpRequest request) throws Exception {
        var subscriber = HttpResponse.BodySubscribers.ofString(java.nio.charset.StandardCharsets.UTF_8);
        request.bodyPublisher().orElseThrow().subscribe(new java.util.concurrent.Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(java.util.concurrent.Flow.Subscription s) { subscriber.onSubscribe(s); }
            public void onNext(ByteBuffer buffer) { subscriber.onNext(List.of(buffer)); }
            public void onError(Throwable error) { subscriber.onError(error); }
            public void onComplete() { subscriber.onComplete(); }
        });
        return subscriber.getBody().toCompletableFuture().get();
    }

    @Test void G02() {
        output("STOP", "{");
        assertThatThrownBy(() -> client.read(photo)).isInstanceOf(Chart.InvalidChart.class);
    }

    @Test void G03() {
        output("STOP", "{\"grid\":[[\"사이즈\",\"총장\"],[\"M\"]]}");
        assertThatThrownBy(() -> client.read(photo)).isInstanceOf(Chart.InvalidChart.class);
    }

    @Test void G04() throws Exception {
        when(http.send(any(), any())).thenThrow(new HttpTimeoutException("timeout"));
        assertThatThrownBy(() -> client.read(photo)).isInstanceOf(ChartReader.TimedOut.class);
    }

    @Test void G05() throws Exception {
        when(response.statusCode()).thenReturn(429);
        assertThatThrownBy(() -> client.read(photo)).isInstanceOf(ChartReader.Unavailable.class);
        verify(http).send(any(), any());
    }

    @Test void G06() {
        for (var reason : List.of("SAFETY", "MAX_TOKENS")) {
            output(reason, "{\"grid\":[[\"사이즈\",\"총장\"],[\"M\",\"80\"]]}");
            assertThatThrownBy(() -> client.read(photo)).isInstanceOf(Chart.InvalidChart.class);
        }
    }
}
