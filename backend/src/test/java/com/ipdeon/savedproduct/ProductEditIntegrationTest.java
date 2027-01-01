package com.ipdeon.savedproduct;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockPart;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.MySqlTest;
import com.ipdeon.image.application.ImageDeletionService;
import com.ipdeon.image.application.ImageStorage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseAvailable")
class ProductEditIntegrationTest extends MySqlTest {
    static final String API = "/api/v1/saved-products";
    static final String PRODUCT = """
            {"name":"바지","brand":"입던","category":"BOTTOM","price":59000,"productUrl":"https://example.org",
             "sizes":[{"sizeLabel":"M","measurements":{"lengthCm":98,"waistWidthCm":38,"hemWidthCm":22}},
                      {"sizeLabel":"L","measurements":{"lengthCm":103,"waistWidthCm":40}}]}
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired JsonMapper json;
    @Autowired PlatformTransactionManager transactions;
    @Autowired ImageDeletionService deletions;
    @MockitoBean ImageStorage storage;
    long member, id, m, l;
    String path;
    JsonNode original;

    @BeforeEach void setup() throws Exception {
        String uid = UUID.randomUUID().toString();
        db.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES ('GOOGLE',?,NOW(),NOW())", uid);
        member = db.queryForObject("SELECT id FROM members WHERE provider_user_id=?", Long.class, uid);
        original = create();
        id = original.get("id").asLong();
        path = API + "/" + id;
        original = read();
        m = original.at("/sizes/0/id").asLong();
        l = original.at("/sizes/1/id").asLong();
    }

    @AfterEach void cleanup() {
        db.update("DELETE FROM product_size_measurements WHERE product_size_id IN (SELECT s.id FROM product_sizes s JOIN saved_products p ON p.id=s.saved_product_id WHERE p.member_id=?)", member);
        db.update("DELETE FROM product_sizes WHERE saved_product_id IN (SELECT id FROM saved_products WHERE member_id=?)", member);
        db.update("DELETE FROM saved_products WHERE member_id=?", member);
        db.update("DELETE FROM pending_image_deletions WHERE member_id=?", member);
        db.update("DELETE FROM members WHERE id=?", member);
    }

    private RequestPostProcessor user(long owner) {
        return oauth2Login().attributes(a -> a.put("memberId", owner));
    }

    private JsonNode parse(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode create() throws Exception {
        return parse(mvc.perform(post(API).with(user(member)).with(csrf().asHeader())
                .contentType("application/json").content(PRODUCT)).andExpect(status().isCreated()));
    }

    private JsonNode read() throws Exception {
        return parse(mvc.perform(get(path).with(user(member))).andExpect(status().isOk()));
    }

    private ResultActions send(String body) throws Exception {
        return mvc.perform(patch(path).with(user(member)).with(csrf().asHeader()).contentType("application/json")
                .content(body.replace("#M", "" + m).replace("#L", "" + l)));
    }

    private JsonNode ok(String body) throws Exception {
        var response = parse(send(body).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")));
        assertThat(read()).isEqualTo(response);
        return response;
    }

    private void bad(String... bodies) throws Exception {
        var before = read();
        for (String body : bodies) send(body).andExpect(status().isBadRequest());
        assertThat(read()).isEqualTo(before);
    }

    private String measurements(String fields) {
        return "{\"sizes\":[{\"id\":#M,\"measurements\":{" + fields + "}}]}";
    }

    private Object time() {
        return db.queryForObject("SELECT updated_at FROM saved_products WHERE id=?", Object.class, id);
    }

    @Test void P01() throws Exception {
        var next = ok("{\"name\":\"데님\"}");
        assertThat(next.get("name").asString()).isEqualTo("데님");
        for (String key : new String[]{"brand","price","sizes"}) assertThat(next.get(key)).isEqualTo(original.get(key));
    }

    @Test void P02() throws Exception {
        var next = ok("{\"brand\":null,\"productUrl\":null,\"price\":null}");
        for (String key : new String[]{"brand","productUrl","price"}) assertThat(next.get(key).isNull()).isTrue();
        assertThat(next.get("sizes")).isEqualTo(original.get("sizes"));
    }

    @Test void P03() throws Exception {
        for (int value : new int[]{0, Integer.MAX_VALUE})
            assertThat(ok("{\"price\":" + value + "}").get("price").asInt()).isEqualTo(value);
    }

    @Test void P04() throws Exception {
        bad("{\"price\":-1}", "{\"price\":1.2}", "{\"price\":\"0\"}", "{\"price\":2147483648}");
    }

    @Test void P05() throws Exception {
        bad("{\"name\":null}", "{\"name\":\" \"}", "{\"category\":null}", "{\"category\":\"SHOE\"}");
    }

    @Test void P06() throws Exception {
        bad("{\"name\":\"" + "가".repeat(201) + "\"}", "{\"brand\":\"" + "b".repeat(101) + "\"}",
                "{\"productUrl\":\"https://a.org/" + "a".repeat(2048) + "\"}", "{\"productUrl\":\"javascript:alert(1)\"}");
    }

    @Test void P07() throws Exception {
        var before = time();
        ok("{}");
        ok("{\"price\":59000,\"sizes\":[{\"id\":#M,\"measurements\":{\"lengthCm\":98}}]}");
        assertThat(time()).isEqualTo(before);
    }

    @Test void P08() throws Exception {
        bad("{\"owner\":7}", "{\"name\":1}", "{\"sizes\":null}", "{\"sizes\":[null]}",
                "{\"sizes\":[{\"measurements\":null}]}", "{\"deletedSizeIds\":null}", "{\"deletedSizeIds\":[null]}",
                "{\"removeImage\":\"true\"}", "{\"sizes\":[{\"key\":0}]}");
    }

    @Test void S01() throws Exception {
        var result = ok("{\"sizes\":[{\"sizeLabel\":\" XL \"}]}");
        assertThat(result.at("/sizes/2/sizeLabel").asString()).isEqualTo("XL");
        assertThat(result.at("/sizes/2/id").asLong()).isGreaterThan(l);
    }

    private void extraCondition() {
        db.update("""
                INSERT INTO product_size_measurements(product_size_id,part,method,measurement_condition,value_cm)
                VALUES (?,'LENGTH','LENGTH','EXTRA',90)
                """, m);
    }

    private int extraCount() {
        return db.queryForObject("""
                SELECT COUNT(*) FROM product_size_measurements
                WHERE product_size_id=? AND measurement_condition='EXTRA' AND value_cm=90
                """, Integer.class, m);
    }

    @Test void S02() throws Exception {
        extraCondition();
        var result = ok(measurements("\"lengthCm\":99.5"));
        assertThat(extraCount()).isEqualTo(1);
        assertThat(result.at("/sizes/0/measurements/lengthCm").asDouble()).isEqualTo(99.5);
        assertThat(result.at("/sizes/0/measurements/waistWidthCm").asInt()).isEqualTo(38);
        assertThat(result.at("/sizes/1")).isEqualTo(original.at("/sizes/1"));
    }

    @Test void S03() throws Exception {
        var result = ok("{\"sizes\":[{\"id\":#M,\"sizeLabel\":null,\"measurements\":{\"lengthCm\":null}}]}");
        assertThat(result.at("/sizes/0/sizeLabel").isNull()).isTrue();
        assertThat(result.at("/sizes/0/measurements/lengthCm").isMissingNode()).isTrue();
        assertThat(result.at("/sizes/0/measurements").size()).isEqualTo(2);
    }

    @Test void S04() throws Exception {
        assertThat(ok("{\"sizes\":[],\"deletedSizeIds\":[]}")).isEqualTo(original);
        assertThat(read().get("sizes").size()).isEqualTo(2);
    }

    @Test void S05() throws Exception {
        extraCondition();
        var result = ok("{\"deletedSizeIds\":[#M]}");
        assertThat(result.at("/sizes/0/id").asLong()).isEqualTo(l);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM product_size_measurements WHERE product_size_id=?", Integer.class, m)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM product_sizes WHERE id=?", Integer.class, m)).isZero();
    }

    @Test void S06() throws Exception {
        upload("{}", photo()).andExpect(status().isOk());
        var key = imageKey();
        assertThat(ok("{\"deletedSizeIds\":[#M,#L]}").get("sizes").size()).isZero();
        assertThat(ok("{\"sizes\":[{\"sizeLabel\":\"M\"}]}").at("/sizes/0/id").asLong()).isGreaterThan(l);
        assertThat(imageKey()).isEqualTo(key);
        verify(storage, never()).delete(key);
    }

    @Test void S07() throws Exception {
        var result = ok("""
                {"price":0,"sizes":[{"id":#M,"measurements":{"lengthCm":102}},{"sizeLabel":"XL"}],"deletedSizeIds":[#L]}
                """);
        assertThat(result.get("price").asInt()).isZero();
        assertThat(result.at("/sizes/0/measurements/lengthCm").asInt()).isEqualTo(102);
        assertThat(result.at("/sizes/1/sizeLabel").asString()).isEqualTo("XL");
        assertThat(result.get("sizes").size()).isEqualTo(2);
    }

    @Test void S08() throws Exception {
        bad("{\"sizes\":[{\"id\":#M},{\"id\":#M}]}", "{\"deletedSizeIds\":[#L,#L]}",
                "{\"sizes\":[{\"id\":#M}],\"deletedSizeIds\":[#M]}", "{\"sizes\":[{\"id\":null}]}",
                "{\"deletedSizeIds\":[0]}", "{\"sizes\":[{\"id\":\"1\"}]}", "{\"deletedSizeIds\":[1.2]}");
    }

    @Test void S09() throws Exception {
        var other = create();
        long foreign = other.at("/sizes/0/id").asLong();
        var before = read();
        send("{\"price\":1,\"sizes\":[{\"id\":" + foreign + ",\"sizeLabel\":\"X\"}]}").andExpect(status().isNotFound());
        send("{\"deletedSizeIds\":[" + foreign + "]}").andExpect(status().isNotFound());
        assertThat(read()).isEqualTo(before);
        assertThat(db.queryForObject("SELECT size_label FROM product_sizes WHERE id=?", String.class, foreign)).isEqualTo("M");
    }

    private void swap(boolean reverse) throws Exception {
        var first = "{\"id\":#M,\"sizeLabel\":\"L\"}";
        var second = "{\"id\":#L,\"sizeLabel\":\"M\"}";
        var result = ok("{\"sizes\":[" + (reverse ? second + "," + first : first + "," + second) + "]}");
        for (int i = 0; i < 2; i++) {
            var row = result.get("sizes").get(i);
            assertThat(row.get("id").asLong()).isEqualTo(i == 0 ? m : l);
            assertThat(row.get("sizeLabel").asString()).isEqualTo(i == 0 ? "L" : "M");
            assertThat(row.get("measurements")).isEqualTo(original.get("sizes").get(i).get("measurements"));
        }
    }

    @Test void U01() throws Exception { swap(false); }
    @Test void U02() throws Exception { swap(true); }

    @Test void U03() throws Exception {
        send("{\"price\":1,\"sizes\":[{\"id\":#M,\"sizeLabel\":\"L\"}]}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errors[0].field").value("sizes[0].sizeLabel"));
        assertThat(read()).isEqualTo(original);
    }

    @Test void U04() throws Exception {
        send("{\"sizes\":[{\"id\":#L,\"sizeLabel\":\"XL\"},{\"sizeLabel\":\" xl \"}]}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SIZE_LABEL_CONFLICT"));
        assertThat(read()).isEqualTo(original);
    }

    @Test void U05() throws Exception {
        var result = ok("""
                {"deletedSizeIds":[#M],"sizes":[{},{"sizeLabel":" "},{"sizeLabel":"Free"},{"sizeLabel":"M"}]}
                """);
        assertThat(result.get("sizes").size()).isEqualTo(5);
        assertThat(result.at("/sizes/4/id").asLong()).isGreaterThan(l);
    }

    @Test void U06() throws Exception {
        var before = time();
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            try { swap(false); } catch (Exception e) { throw new AssertionError(e); }
            tx.setRollbackOnly();
        });
        assertThat(read()).isEqualTo(original);
        assertThat(time()).isEqualTo(before);
    }

    @Test void M01() throws Exception {
        extraCondition();
        var result = ok("""
                {"category":"TOP","sizes":[{"id":#M,"measurements":{"chestWidthCm":51}}]}
                """);
        assertThat(extraCount()).isZero();
        assertThat(result.at("/sizes/0/measurements").size()).isEqualTo(1);
        assertThat(result.at("/sizes/0/measurements/chestWidthCm").asInt()).isEqualTo(51);
        assertThat(result.at("/sizes/1/measurements").size()).isZero();
        assertThat(result.at("/sizes/1/sizeLabel").asString()).isEqualTo("L");
    }

    @Test void M02() throws Exception {
        assertThat(ok("{\"category\":\"BOTTOM\"}")).isEqualTo(original);
    }

    @Test void M03() throws Exception {
        bad(measurements("\"armholeCm\":null"), measurements("\"chestWidthCm\":51"),
                measurements("\"lengthCm\":99.12"), measurements("\"lengthCm\":0"), measurements("\"lengthCm\":301"),
                "{\"sizes\":[{\"sizeLabel\":\"" + "a".repeat(31) + "\"}]}");
    }

    private JsonNode band() throws Exception {
        return ok(measurements("\"waistWidthCm\":null,\"waistMinCm\":32,\"waistMaxCm\":45")).at("/sizes/0/measurements");
    }

    @Test void M04() throws Exception {
        var range = band();
        assertThat(range.has("waistWidthCm")).isFalse();
        assertThat(range.get("waistMinCm").asInt()).isEqualTo(32);
        assertThat(range.get("waistMaxCm").asInt()).isEqualTo(45);
    }

    @Test void M05() throws Exception {
        band();
        var next = ok(measurements("\"waistMinCm\":34")).at("/sizes/0/measurements");
        assertThat(next.get("waistMinCm").asInt()).isEqualTo(34);
        assertThat(next.get("waistMaxCm").asInt()).isEqualTo(45);
        assertThat(ok(measurements("\"waistWidthCm\":38,\"waistMinCm\":null,\"waistMaxCm\":null"))).isEqualTo(original);
    }

    @Test void M06() throws Exception {
        bad(measurements("\"waistMinCm\":32,\"waistMaxCm\":45"),
                measurements("\"waistWidthCm\":null,\"waistMinCm\":32"),
                measurements("\"waistWidthCm\":null,\"waistMinCm\":45,\"waistMaxCm\":32"));
    }

    private MockPart image(byte[] bytes) { return new MockPart("image", "a.png", bytes, MediaType.IMAGE_PNG); }

    private MockPart photo() throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return image(bytes.toByteArray());
    }

    private ResultActions upload(String body, MockPart... files) throws Exception {
        var data = new MockPart("data", null, body.getBytes(UTF_8), MediaType.APPLICATION_JSON);
        return mvc.perform(multipart(HttpMethod.PATCH, path).part(data).part(files).with(user(member)).with(csrf().asHeader()));
    }

    private String imageKey() {
        return db.queryForObject("SELECT image_key FROM saved_products WHERE id=?", String.class, id);
    }

    @Test void I01() throws Exception {
        var before = time();
        upload("{}", photo()).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(path + "/image"));
        assertThat(time()).isNotEqualTo(before);
        verify(storage).save(eq(imageKey()), any());
    }

    @Test void I02() throws Exception {
        upload("{}", photo()).andExpect(status().isOk());
        var key = imageKey();
        upload("{\"name\":\"신상\"}", photo()).andExpect(status().isOk());
        assertThat(read().get("name").asString()).isEqualTo("신상");
        assertThat(imageKey()).isNotNull().isNotEqualTo(key);
        verify(storage).delete(key);
    }

    @Test void I03() throws Exception {
        upload("{}", photo()).andExpect(status().isOk());
        var key = imageKey();
        assertThat(ok("{\"removeImage\":true}")).isEqualTo(original);
        assertThat(imageKey()).isNull();
        verify(storage).delete(key);
    }

    @Test void I04() throws Exception {
        upload("{}", photo()).andExpect(status().isOk());
        var key = imageKey();
        upload("{\"removeImage\":true}", photo()).andExpect(status().isBadRequest());
        assertThat(imageKey()).isEqualTo(key);
    }

    @Test void I05() throws Exception {
        var body = "{\"price\":1}";
        upload(body, photo(), photo()).andExpect(status().isBadRequest());
        upload(body, image(new byte[0])).andExpect(status().isBadRequest());
        upload(body, image(new byte[32])).andExpect(status().is(415));
        upload(body, image(new byte[5242881])).andExpect(status().is(413));
        assertThat(read()).isEqualTo(original);
    }

    @Test void I06() throws Exception {
        upload("{}", photo()).andExpect(status().isOk());
        var key = imageKey();
        doThrow(new IOException()).when(storage).save(anyString(), any());
        upload("{\"price\":1,\"deletedSizeIds\":[#M]}".replace("#M", "" + m), photo()).andExpect(status().is(500));
        assertThat(imageKey()).isEqualTo(key);
        assertThat(read().get("sizes")).isEqualTo(original.get("sizes"));
        doThrow(new IOException()).doNothing().when(storage).delete(key);
        ok("{\"removeImage\":true}");
        long task = db.queryForObject("SELECT id FROM pending_image_deletions WHERE image_key=? AND retry_count=1", Long.class, key);
        db.update("UPDATE pending_image_deletions SET next_attempt_at=NOW() WHERE id=?", task);
        deletions.attempt(task);
        verify(storage, times(2)).delete(key);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pending_image_deletions WHERE id=?", Integer.class, task)).isZero();
    }

    private ResultActions remove() throws Exception {
        return mvc.perform(delete(path).with(user(member)).with(csrf().asHeader()));
    }

    @Test void D01() throws Exception {
        upload("{}", photo()).andExpect(status().isOk());
        var key = imageKey();
        remove().andExpect(status().isNoContent());
        assertThat(db.queryForObject("SELECT deleted_at FROM saved_products WHERE id=?", Object.class, id)).isNotNull();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM product_sizes WHERE saved_product_id=?", Integer.class, id)).isEqualTo(2);
        assertThat(imageKey()).isNull();
        verify(storage).delete(key);
    }

    @Test void D02() throws Exception {
        upload("{}", photo()).andExpect(status().isOk());
        remove().andExpect(status().isNoContent());
        mvc.perform(get(path).with(user(member))).andExpect(status().isNotFound());
        mvc.perform(get(path + "/image").with(user(member))).andExpect(status().isNotFound());
        send("{}").andExpect(status().isNotFound());
        remove().andExpect(status().isNotFound());
        mvc.perform(get(API).with(user(member))).andExpect(jsonPath("$.items").isEmpty());
    }

    @Test void D03() throws Exception {
        mvc.perform(patch(path).with(user(member + 1)).with(csrf().asHeader()).contentType("application/json")
                .content("{\"price\":1}")).andExpect(status().isNotFound());
        mvc.perform(delete(path).with(user(member + 1)).with(csrf().asHeader())).andExpect(status().isNotFound());
        assertThat(read()).isEqualTo(original);
    }

    @Test void D04() throws Exception {
        path = API + "/" + Long.MAX_VALUE;
        send("{}").andExpect(status().isNotFound());
        remove().andExpect(status().isNotFound());
    }

    @Test void D05() throws Exception {
        mvc.perform(patch(path).with(csrf().asHeader()).contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(delete(path).with(csrf().asHeader())).andExpect(status().isUnauthorized());
    }

    @Test void D06() throws Exception {
        mvc.perform(patch(path).with(user(member)).contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mvc.perform(delete(path).with(user(member))).andExpect(status().isForbidden());
    }

    @Test void D07() throws Exception {
        for (var invalid : new String[]{"0","-1","abc"}) {
            path = API + "/" + invalid;
            send("{}").andExpect(status().isBadRequest());
            remove().andExpect(status().isBadRequest());
        }
    }

    private void concurrent(String first, String second, int status) throws Exception {
        var started = new CountDownLatch(1);
        var later = new TransactionTemplate(transactions).execute(tx -> {
            try {
                if (first == null) remove().andExpect(status().isNoContent());
                else send(first).andExpect(status().isOk());
                var result = CompletableFuture.supplyAsync(() -> {
                    started.countDown();
                    try { return send(second).andReturn().getResponse().getStatus(); }
                    catch (Exception e) { throw new AssertionError(e); }
                });
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> result.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return result;
            } catch (Exception e) { throw new AssertionError(e); }
        });
        assertThat(later.get(10, TimeUnit.SECONDS)).isEqualTo(status);
    }

    @Test void C01() throws Exception {
        concurrent("{\"name\":\"데님\"}", "{\"price\":1}", 200);
        var next = read();
        assertThat(next.get("name").asString()).isEqualTo("데님");
        assertThat(next.get("price").asInt()).isEqualTo(1);
    }

    @Test void C02() throws Exception { concurrent(null, "{\"price\":1}", 404); }

    @Test void C03() throws Exception {
        String add = "{\"sizes\":[{\"sizeLabel\":\"XL\"}]}";
        concurrent(add, add, 409);
        assertThat(read().get("sizes").size()).isEqualTo(3);
    }

    @Test void C04() throws Exception {
        for (var body : new String[]{"{\"sizes\":[{}]}", measurements("\"lengthCm\":99"), "{\"deletedSizeIds\":[#L]}"}) {
            create();
            var before = time();
            ok(body);
            assertThat(time()).isNotEqualTo(before);
            mvc.perform(get(API).with(user(member))).andExpect(jsonPath("$.items[0].id").value(id));
        }
    }
}
