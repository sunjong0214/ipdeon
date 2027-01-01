package com.ipdeon.wardrobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockPart;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.MySqlTest;
import com.ipdeon.image.application.ImageStorage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseAvailable")
class PurchaseIntegrationTest extends MySqlTest {
    static final String CLOTHES = "/api/v1/clothes";
    static final String PRODUCTS = "/api/v1/saved-products";
    static final String TOP = """
            {"name":"니트","category":"TOP","brand":"입던","productUrl":"https://example.org","price":59000,
             "sizes":[{"sizeLabel":"M","measurements":{"chestWidthCm":55}},
                      {"sizeLabel":"L","measurements":{"lengthCm":70,"chestWidthCm":58,"sleeveLengthCm":62}}]}
            """;
    static final String DIRECT = "{\"name\":\"내 옷\",\"category\":\"TOP\"}";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired JsonMapper json;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean ImageStorage storage;
    long owner, product, large;
    String input, path;

    @BeforeEach void setup() throws Exception {
        String uid = UUID.randomUUID().toString();
        db.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES('GOOGLE',?,NOW(),NOW())", uid);
        owner = db.queryForObject("SELECT id FROM members WHERE provider_user_id=?", Long.class, uid);
        var saved = save(TOP);
        product = saved.get("id").asLong();
        path = PRODUCTS + "/" + product;
        large = saved.at("/sizes/1/id").asLong();
        input = purchase(saved, 1);
    }

    @AfterEach void cleanup() {
        db.update("DELETE FROM clothing_measurements WHERE clothing_id IN (SELECT id FROM clothes WHERE member_id=?)", owner);
        db.update("DELETE FROM clothes WHERE member_id=?", owner);
        db.update("DELETE FROM product_size_measurements WHERE product_size_id IN (SELECT s.id FROM product_sizes s JOIN saved_products p ON p.id=s.saved_product_id WHERE p.member_id=?)", owner);
        db.update("DELETE FROM product_sizes WHERE saved_product_id IN (SELECT id FROM saved_products WHERE member_id=?)", owner);
        db.update("DELETE FROM saved_products WHERE member_id=?", owner);
        db.update("DELETE FROM pending_image_deletions WHERE member_id=?", owner);
        db.update("DELETE FROM members WHERE id=?", owner);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(oauth2Login().attributes(a -> a.put("memberId", owner)))
                .with(csrf().asHeader()).contentType("application/json").content(body));
    }

    private JsonNode parse(ResultActions response) throws Exception {
        return json.readTree(response.andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode save(String value) throws Exception {
        return parse(send(post(PRODUCTS), value).andExpect(status().isCreated()));
    }

    private String purchase(JsonNode saved, int index) {
        var size = saved.get("sizes").get(index);
        return """
                {"name":%s,"category":%s,"brand":%s,"productUrl":%s,"sizeLabel":%s,"measurements":%s,
                 "source":{"savedProductId":%s,"sizeId":%s}}
                """.formatted(saved.get("name"), saved.get("category"), saved.get("brand"), saved.get("productUrl"),
                size.get("sizeLabel"), size.get("measurements"), saved.get("id"), size.get("id"));
    }

    private JsonNode read(String url) throws Exception {
        return parse(send(get(url), "").andExpect(status().isOk()));
    }

    private JsonNode register(String value) throws Exception {
        var response = send(post(CLOTHES), value).andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"));
        var location = CLOTHES + "/" + parse(response).get("id").asLong();
        response.andExpect(header().string("Location", location));
        return read(location);
    }

    private int count() {
        return db.queryForObject("SELECT COUNT(*) FROM clothes WHERE member_id=?", Integer.class, owner);
    }

    private void rejected(String value, int code) throws Exception {
        send(post(CLOTHES), value).andExpect(status().is(code))
                .andExpect(jsonPath("$.code").value(code == 404 ? "NOT_FOUND" : "INVALID_INPUT"));
        assertThat(count()).isZero();
    }

    private ResultActions photo(String url, String value) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 4, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return mvc.perform(multipart(url)
                .part(new MockPart("data", null, value.getBytes(UTF_8), MediaType.APPLICATION_JSON))
                .part(new MockPart("image", "photo.png", bytes.toByteArray(), MediaType.IMAGE_PNG))
                .with(oauth2Login().attributes(a -> a.put("memberId", owner))).with(csrf().asHeader()));
    }

    @Test void P01() throws Exception {
        var before = read(path);
        assertThat(register(input).get("sizeLabel").asString()).isEqualTo("L");
        assertThat(count()).isOne();
        assertThat(read(path)).isEqualTo(before);
    }

    @Test void P02() throws Exception {
        var item = register(input);
        assertThat(item.get("name").asString()).isEqualTo("니트");
        assertThat(item.get("brand").asString()).isEqualTo("입던");
        assertThat(item.get("productUrl").asString()).isEqualTo("https://example.org");
        assertThat(item.has("source") || item.has("price")).isFalse();
    }

    @Test void P03() throws Exception {
        var item = register(input);
        assertThat(item.get("fitStatus").asString()).isEqualTo("UNRATED");
        assertThat(item.get("dissatisfactionReason").isNull()).isTrue();
    }

    @Test void P04() throws Exception {
        var saved = parse(photo(PRODUCTS, TOP).andExpect(status().isCreated()));
        var item = register(purchase(saved, 1));
        assertThat(item.get("imageUrl").isNull()).isTrue();
        assertThat(read(PRODUCTS + "/" + saved.get("id")).get("imageUrl")).isEqualTo(saved.get("imageUrl"));
        verify(storage, times(1)).save(anyString(), any());
        verifyNoMoreInteractions(storage);
    }

    @Test void P05() throws Exception {
        var saved = parse(photo(PRODUCTS, TOP).andExpect(status().isCreated()));
        var item = parse(photo(CLOTHES, purchase(saved, 1)).andExpect(status().isCreated()));
        String key = db.queryForObject("SELECT image_key FROM clothes WHERE id=?", String.class, item.get("id").asLong());
        String original = db.queryForObject("SELECT image_key FROM saved_products WHERE id=?", String.class, saved.get("id").asLong());
        assertThat(key).isNotBlank().isNotEqualTo(original);
        verify(storage).save(eq(key), any());
        verify(storage).save(eq(original), any());
    }

    @Test void P06() throws Exception {
        var saved = save("""
                {"name":"니트","category":"TOP","sizes":[{"measurements":{"lengthCm":60}},{"measurements":{"lengthCm":70}}]}
                """);
        var item = register(purchase(saved, 1));
        assertThat(item.get("sizeLabel").isNull()).isTrue();
        assertThat(item.at("/measurements/lengthCm").asInt()).isEqualTo(70);
    }

    @Test void M01() throws Exception {
        var item = register(input);
        assertThat(item.get("category").asString()).isEqualTo("TOP");
        assertThat(item.at("/measurements/lengthCm").asInt()).isEqualTo(70);
        assertThat(item.at("/measurements/chestWidthCm").asInt()).isEqualTo(58);
        assertThat(item.at("/measurements/sleeveLengthCm").asInt()).isEqualTo(62);
    }

    private JsonNode pants(String fields) throws Exception {
        return save("""
                {"name":"바지","category":"BOTTOM","sizes":[{"sizeLabel":"Free","measurements":{%s}}]}
                """.formatted(fields));
    }

    @Test void M02() throws Exception {
        var item = register(purchase(pants("\"waistWidthCm\":39,\"lengthCm\":100.5"), 0));
        assertThat(item.at("/measurements/waistWidthCm").asInt()).isEqualTo(39);
        assertThat(item.at("/measurements/lengthCm").asDouble()).isEqualTo(100.5);
    }

    @Test void M03() throws Exception {
        var cm = register(purchase(pants("\"waistMinCm\":32,\"waistMaxCm\":45"), 0)).get("measurements");
        assertThat(cm.get("waistMinCm").asInt()).isEqualTo(32);
        assertThat(cm.get("waistMaxCm").asInt()).isEqualTo(45);
        assertThat(cm.has("waistWidthCm")).isFalse();
    }

    @Test void M04() throws Exception {
        var saved = save("{\"name\":\"상의\",\"category\":\"TOP\",\"sizes\":[{},{\"sizeLabel\":\"Free\"}]}");
        var item = register(purchase(saved, 0));
        assertThat(item.get("sizeLabel").isNull()).isTrue();
        assertThat(item.get("measurements").size()).isZero();
        assertThat(register(purchase(saved, 1)).get("sizeLabel").asString()).isEqualTo("Free");
    }

    @Test void M05() throws Exception {
        rejected(input.replace("\"sizeLabel\":\"L\",", ""), 400);
        rejected(input.replaceFirst("\"measurements\":\\{[^}]*},", ""), 400);
        rejected(input.replaceFirst("\"measurements\":\\{[^}]*}", "\"measurements\":null"), 400);
    }

    @Test void E01() throws Exception {
        var before = read(path);
        var item = register(input.replace("니트", "내 니트").replace("입던", "다른 브랜드")
                .replace("example.org", "example.com").replace("\"L\"", "\"XL\"")
                .replace("\"chestWidthCm\":58", "\"chestWidthCm\":57")
                .replace("\"source\":", "\"fitStatus\":\"LIKE\",\"source\":"));
        assertThat(item.get("name").asString()).isEqualTo("내 니트");
        assertThat(item.get("brand").asString()).isEqualTo("다른 브랜드");
        assertThat(item.get("productUrl").asString()).isEqualTo("https://example.com");
        assertThat(item.get("sizeLabel").asString()).isEqualTo("XL");
        assertThat(item.at("/measurements/chestWidthCm").asInt()).isEqualTo(57);
        assertThat(item.get("fitStatus").asString()).isEqualTo("LIKE");
        assertThat(read(path)).isEqualTo(before);
    }

    private void changeSize() throws Exception {
        send(patch(path), """
                {"sizes":[{"id":%d,"sizeLabel":"XL","measurements":{"chestWidthCm":60}}]}
                """.formatted(large)).andExpect(status().isOk());
    }

    @Test void E02() throws Exception {
        changeSize();
        assertThat(register(input).at("/measurements/chestWidthCm").asInt()).isEqualTo(58);
    }

    @Test void E03() throws Exception {
        String name = "옷".repeat(101);
        var saved = save(TOP.replace("니트", name));
        var value = purchase(saved, 1);
        rejected(value, 400);
        assertThat(register(value.replace(name, name.substring(1))).get("name").asString()).hasSize(100);
        assertThat(read(PRODUCTS + "/" + saved.get("id")).get("name").asString()).isEqualTo(name);
    }

    @Test void E04() throws Exception {
        rejected(input.replace("TOP", "BOTTOM"), 400);
        rejected(purchase(pants("\"waistMinCm\":32,\"waistMaxCm\":45"), 0)
                .replace("waistMaxCm", "lengthCm"), 400);
        rejected(input.replace("\"source\":", "\"fitStatus\":\"LIKE\",\"dissatisfactionReason\":\"TOO_BIG\",\"source\":"), 400);
    }

    @Test void S01() throws Exception {
        mvc.perform(post(CLOTHES).with(csrf()).contentType("application/json").content(input))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(CLOTHES).with(oauth2Login().attributes(a -> a.put("memberId", owner)))
                .contentType("application/json").content(input)).andExpect(status().isForbidden());
    }

    @Test void S02() throws Exception {
        mvc.perform(post(CLOTHES).with(oauth2Login().attributes(a -> a.put("memberId", owner + 1)))
                .with(csrf()).contentType("application/json").content(input))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        rejected(input.replace("\"savedProductId\":" + product, "\"savedProductId\":9223372036854775807"), 404);
        send(delete(path), "").andExpect(status().isNoContent());
        rejected(input, 404);
        photo(CLOTHES, input).andExpect(status().isNotFound());
        verifyNoInteractions(storage);
        assertThat(count()).isZero();
    }

    private void removeSize() throws Exception {
        send(patch(path), "{\"deletedSizeIds\":[" + large + "]}").andExpect(status().isOk());
    }

    @Test void S03() throws Exception {
        var other = save(TOP);
        rejected(input.replace("\"sizeId\":" + large, "\"sizeId\":" + other.at("/sizes/1/id")), 404);
        removeSize();
        rejected(input, 404);
    }

    @Test void S04() throws Exception {
        for (String source : List.of("null", "{}", "[]", "{\"savedProductId\":1}", "{\"sizeId\":1}",
                "{\"savedProductId\":\"1\",\"sizeId\":1}", "{\"savedProductId\":1,\"sizeId\":1.0}",
                "{\"savedProductId\":0,\"sizeId\":1}", "{\"savedProductId\":1,\"sizeId\":-1}",
                "{\"savedProductId\":1,\"sizeId\":9223372036854775808}",
                "{\"savedProductId\":1,\"sizeId\":1,\"price\":1}")) {
            rejected(input.substring(0, input.indexOf("\"source\":")) + "\"source\":" + source + "}", 400);
        }
    }

    @Test void S05() throws Exception { deletionWins(true); }
    @Test void S06() throws Exception { deletionWins(false); }

    private void deletionWins(boolean wholeProduct) throws Exception {
        var started = new CountDownLatch(1);
        var later = new TransactionTemplate(transactions).execute(tx -> {
            try {
                if (wholeProduct) send(delete(path), "").andExpect(status().isNoContent());
                else removeSize();
                var result = CompletableFuture.supplyAsync(() -> {
                    started.countDown();
                    try {
                        return send(post(CLOTHES), input).andReturn().getResponse().getStatus();
                    } catch (Exception e) { throw new AssertionError(e); }
                });
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> result.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return result;
            } catch (Exception e) { throw new AssertionError(e); }
        });
        assertThat(later.get(10, TimeUnit.SECONDS)).isEqualTo(404);
        assertThat(count()).isZero();
    }

    @Test void I01() throws Exception {
        var before = read(path);
        String url = CLOTHES + "/" + register(input).get("id");
        send(patch(url), "{\"measurements\":{\"lengthCm\":65}}").andExpect(status().isOk());
        send(delete(url), "").andExpect(status().isNoContent());
        assertThat(read(path)).isEqualTo(before);
    }

    @Test void I02() throws Exception {
        var item = register(input);
        changeSize();
        removeSize();
        assertThat(read(CLOTHES + "/" + item.get("id"))).isEqualTo(item);
    }

    @Test void I03() throws Exception {
        var item = register(input);
        send(delete(path), "").andExpect(status().isNoContent());
        assertThat(read(CLOTHES + "/" + item.get("id"))).isEqualTo(item);
        var other = save(TOP);
        send(post("/api/v1/comparisons"), """
                {"savedProductId":%s,"referenceClothingId":%s}
                """.formatted(other.get("id"), item.get("id"))).andExpect(status().isOk());
    }

    @Test void I04() throws Exception {
        assertThat(register(input).get("id")).isNotEqualTo(register(input).get("id"));
        assertThat(count()).isEqualTo(2);
    }

    @Test void D01() throws Exception {
        assertThat(register(DIRECT).get("measurements").size()).isZero();
    }

    @Test void D02() throws Exception {
        var item = parse(photo(CLOTHES, DIRECT).andExpect(status().isCreated()));
        assertThat(item.get("imageUrl").asString()).isEqualTo(CLOTHES + "/" + item.get("id") + "/image");
    }
}
