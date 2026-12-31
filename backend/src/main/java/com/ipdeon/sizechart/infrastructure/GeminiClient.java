package com.ipdeon.sizechart.infrastructure;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.sizechart.application.ChartReader;
import com.ipdeon.sizechart.domain.Chart;
import com.ipdeon.sizechart.domain.OptionResolver.Analysis;
import com.ipdeon.sizechart.domain.OptionResolver.Answer;

@Component
public final class GeminiClient implements ChartReader {
    private static final URI ENDPOINT = URI.create(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent");
    private final String key;
    private final HttpClient http;
    private final JsonMapper json;
    private final Prompt image;
    private final Prompt extra;

    @Autowired
    public GeminiClient(@Value("${GEMINI_API_KEY:}") String key, JsonMapper json) throws IOException {
        this(key, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    GeminiClient(String key, JsonMapper json, HttpClient http) throws IOException {
        this.key = key.strip();
        this.json = json;
        this.http = http;
        image = prompt("image");
        extra = prompt("extra");
    }

    private record Prompt(String text, JsonNode config) {}

    private Prompt prompt(String name) throws IOException {
        var text = new ClassPathResource("sizechart/" + name + ".txt").getContentAsString(StandardCharsets.UTF_8);
        var config = new ClassPathResource("sizechart/" + name + ".json").getContentAsString(StandardCharsets.UTF_8);
        return new Prompt(text, json.readTree(config));
    }

    @Override
    public boolean configured() { return !key.isBlank(); }

    @Override
    public Chart read(Photo photo) {
        var data = Map.of("mimeType", photo.contentType(), "data", Base64.getEncoder().encodeToString(photo.content()));
        return parseChart(generate(image, Map.of("inlineData", data), 30));
    }

    Chart parseChart(JsonNode result) {
        var rows = new ArrayList<List<String>>();
        if (!result.path("grid").isArray()) throw new Chart.InvalidChart();
        for (var row : result.path("grid")) rows.add(strings(row));
        return new Chart(rows);
    }

    @Override
    public List<Answer> ask(Analysis input) {
        var chart = input.chart();
        var query = Map.of("title", chart.title(), "columns", chart.grid().getFirst().subList(1, chart.width()),
                "rows", chart.grid().stream().skip(1).map(List::getFirst).toList(),
                "targets", input.targets().stream().map(p -> List.of(p.r(), p.c(), chart.cell(p))).toList());
        return parseAnswers(generate(extra, Map.of("text", json.writeValueAsString(query)), 15));
    }

    List<Answer> parseAnswers(JsonNode result) {
        var answers = new ArrayList<Answer>();
        if (!result.path("answers").isArray()) throw new Chart.InvalidChart();
        for (var a : result.path("answers")) {
            if (!a.path("r").isInt() || !a.path("c").isInt()) throw new Chart.InvalidChart();
            answers.add(new Answer(a.path("r").intValue(), a.path("c").intValue(),
                    a.path("kind").asString(""), strings(a.path("roles")), a.path("evidence").asString("")));
        }
        return answers;
    }

    private List<String> strings(JsonNode array) {
        if (!array.isArray()) throw new Chart.InvalidChart();
        var result = new ArrayList<String>();
        for (var item : array) {
            if (!item.isString()) throw new Chart.InvalidChart();
            result.add(item.asString());
        }
        return result;
    }

    private JsonNode generate(Prompt prompt, Map<String, ?> input, int seconds) {
        if (!configured()) throw new Unavailable();
        var contents = List.of(Map.of("parts", List.of(Map.of("text", prompt.text()), input)));
        var body = json.writeValueAsBytes(Map.of("contents", contents, "generationConfig", prompt.config()));
        try {
            var request = HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofSeconds(seconds))
                    .header("x-goog-api-key", key).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) throw new Unavailable();
            var candidate = json.readTree(response.body()).path("candidates").path(0);
            if (!"STOP".equals(candidate.path("finishReason").asString(""))) throw new Chart.InvalidChart();
            var output = new StringBuilder();
            for (var part : candidate.path("content").path("parts")) {
                if (!part.path("thought").asBoolean(false)) output.append(part.path("text").asString(""));
            }
            return json.readTree(output.toString());
        } catch (HttpTimeoutException e) {
            throw new TimedOut();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unavailable();
        } catch (IOException | IllegalArgumentException e) {
            throw new Unavailable();
        } catch (JacksonException e) {
            throw new Chart.InvalidChart();
        }
    }
}
