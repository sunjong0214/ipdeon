package com.ipdeon.savedproduct;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockPart;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.MySqlTest;
import com.ipdeon.image.application.ImageStorage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseAvailable")
class ProductIntegrationTest extends MySqlTest {
    private static final String API = "/api/v1/saved-products";
    private static final String COMPARE = "/api/v1/comparisons";
    private static final String BASIC = "{\"name\":\"니트\",\"category\":\"TOP\"}";
    private static final String BAND = """
            {"name":"데님","category":"BOTTOM","sizes":[{"sizeLabel":"M","measurements":{
              "waistMinCm":32,"waistMaxCm":45,"lengthCm":98}}]}
            """;
    @TempDir static Path directory;
    @DynamicPropertySource
    static void images(DynamicPropertyRegistry properties) {
        properties.add("ipdeon.images.directory", directory::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired JsonMapper json;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean ImageStorage storage;
    long member;

    @BeforeEach void setup() {
        String uid = UUID.randomUUID().toString();
        db.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES ('GOOGLE',?,NOW(),NOW())", uid);
        member = db.queryForObject("SELECT id FROM members WHERE provider_user_id=?", Long.class, uid);
    }

    @AfterEach void cleanup() throws IOException {
        db.update("DELETE FROM product_size_measurements WHERE product_size_id IN (SELECT s.id FROM product_sizes s JOIN saved_products p ON p.id=s.saved_product_id WHERE p.member_id=?)", member);
        db.update("DELETE FROM product_sizes WHERE saved_product_id IN (SELECT id FROM saved_products WHERE member_id=?)", member);
        db.update("DELETE FROM saved_products WHERE member_id=?", member);
        db.update("DELETE FROM pending_image_deletions WHERE member_id=?", member);
        db.update("DELETE FROM members WHERE id=?", member);
        try (var files = Files.list(directory)) {
            for (var file : files.toList()) Files.delete(file);
        }
    }

    private RequestPostProcessor as(long id) {
        return oauth2Login().attributes(attrs -> attrs.put("memberId", id));
    }

    private ResultActions send(String api, String body) throws Exception {
        return mvc.perform(post(api).with(as(member)).with(csrf().asHeader()).contentType("application/json").content(body));
    }

    private ResultActions save(String body) throws Exception {
        return send(API, body).andExpect(status().isCreated());
    }

    private int products() {
        return db.queryForObject("SELECT COUNT(*) FROM saved_products WHERE member_id=?", Integer.class, member);
    }

    private static String top(String sizes) {
        return "{\"name\":\"니트\",\"category\":\"TOP\",\"sizes\":[" + sizes + "]}";
    }

    @Test void P01() throws Exception {
        var response = save(BASIC).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.brand").value(nullValue())).andExpect(jsonPath("$.price").value(nullValue()))
                .andExpect(jsonPath("$.imageUrl").value(nullValue())).andExpect(jsonPath("$.sizes").isEmpty())
                .andReturn().getResponse();
        long id = json.readTree(response.getContentAsByteArray()).get("id").asLong();
        assertThat(response.getHeader("Location")).isEqualTo(API + "/" + id);
        assertThat(db.queryForObject("SELECT member_id FROM saved_products WHERE id=?", Long.class, id)).isEqualTo(member);
    }

    @Test void P02() throws Exception {
        save("""
                {"name":"니트","category":"TOP","brand":"입던","productUrl":"https://example.com/p","price":59000}
                """).andExpect(jsonPath("$.price").value(59000)).andExpect(jsonPath("$.brand").value("입던"));
        assertThat(db.queryForMap("SELECT brand,price,product_url FROM saved_products WHERE member_id=?", member))
                .containsEntry("price", 59000).containsEntry("brand", "입던").containsEntry("product_url", "https://example.com/p");
    }

    @Test void P03() throws Exception {
        var response = save(top("""
                {"sizeLabel":"L","measurements":{"chestWidthCm":55.5}},
                {"sizeLabel":"M","measurements":{"chestWidthCm":50}}
                """)).andExpect(jsonPath("$.sizes[0].sizeLabel").value("L"))
                .andExpect(jsonPath("$.sizes[1].sizeLabel").value("M")).andReturn().getResponse();
        var sizes = json.readTree(response.getContentAsByteArray()).get("sizes");
        var ids = db.queryForList("SELECT s.id FROM product_sizes s JOIN saved_products p ON s.saved_product_id=p.id WHERE p.member_id=? ORDER BY s.id", Long.class, member);
        assertThat(ids).containsExactly(sizes.get(0).get("id").asLong(), sizes.get(1).get("id").asLong()).doesNotHaveDuplicates();
        assertThat(db.queryForList("SELECT value_cm FROM product_size_measurements WHERE product_size_id IN (?,?) AND part='CHEST' AND method='FLAT' ORDER BY product_size_id",
                Double.class, ids.getFirst(), ids.getLast())).containsExactly(55.5, 50.0);
    }

    @Test void P04() throws Exception {
        save("{\"name\":\"니트\",\"category\":\"TOP\",\"sizes\":[],\"price\":0}").andExpect(jsonPath("$.price").value(0));
        assertThat(db.queryForObject("SELECT price FROM saved_products WHERE member_id=?", Integer.class, member)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM product_sizes WHERE saved_product_id IN (SELECT id FROM saved_products WHERE member_id=?)", Integer.class, member)).isZero();
    }

    @Test void P05() throws Exception {
        save("""
                {"name":"%s","category":"TOP","brand":"%s","productUrl":"%s","price":2147483647}
                """.formatted("가".repeat(200), "B".repeat(100), "https://a.co/" + "p".repeat(2035)))
                .andExpect(jsonPath("$.price").value(Integer.MAX_VALUE));
    }

    @Test void P06() throws Exception {
        save(BAND);
        save(BAND);
        assertThat(products()).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM clothes WHERE member_id=?", Integer.class, member)).isZero();
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of(
                arguments("V01", "{\"category\":\"TOP\"}"), arguments("V01", BASIC.replace("니트", " ")),
                arguments("V02", BASIC.replace("니트", "가".repeat(201))),
                arguments("V03", "{\"name\":\"니트\"}"), arguments("V03", BASIC.replace("TOP", "BAG")),
                arguments("V04", extra("brand", "\"" + "b".repeat(101) + "\"")),
                arguments("V05", extra("productUrl", "\"https://a.co/" + "p".repeat(2036) + "\"")),
                arguments("V05", extra("productUrl", "\"ftp://example.com\"")),
                arguments("V06", extra("price", "-1")), arguments("V07", extra("price", "59000.5")),
                arguments("V07", extra("price", "\"59000\"")), arguments("V08", extra("price", "2147483648")),
                arguments("M02", BAND.replace("\"waistMinCm\"", "\"waistWidthCm\":38,\"waistMinCm\"")),
                arguments("M03", BAND.replace("\"waistMaxCm\":45,", "")),
                arguments("M03", BAND.replace(":45", ":30")),
                arguments("M04", BAND.replace("BOTTOM", "TOP")),
                arguments("M04", BAND.replace("lengthCm", "chestWidthCm")),
                arguments("M06", BAND.replace(":98", ":0")), arguments("M06", BAND.replace(":98", ":300.1")),
                arguments("M07", BAND.replace(":98", ":1.25")), arguments("M07", BAND.replace(":98", ":\"98\"")));
    }

    private static String extra(String key, String value) {
        return BASIC.substring(0, BASIC.length() - 1) + ",\"" + key + "\":" + value + "}";
    }

    @ParameterizedTest(name = "{0} / {index}")
    @MethodSource("invalidFields")
    void invalid(String id, String body) throws Exception {
        send(API, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        assertThat(products()).isZero();
    }

    @Test void M01() throws Exception {
        save(BAND).andExpect(jsonPath("$.sizes[0].measurements.waistMinCm").value(32));
        var rows = db.queryForList("""
                SELECT m.* FROM product_size_measurements m JOIN product_sizes s ON m.product_size_id=s.id
                JOIN saved_products p ON s.saved_product_id=p.id WHERE p.member_id=? ORDER BY part
                """, member);
        assertThat(rows).hasSize(2);
        assertThat(rows.getFirst()).containsEntry("part", "LENGTH").containsEntry("measurement_condition", "DEFAULT");
        assertThat(rows.getLast()).containsEntry("part", "WAIST").containsEntry("measurement_condition", "ELASTIC")
                .containsEntry("value_cm", null).containsEntry("min_cm", new java.math.BigDecimal("32.0"))
                .containsEntry("max_cm", new java.math.BigDecimal("45.0"));
    }

    @Test void M05() throws Exception {
        save(top("{\"sizeLabel\":\"F\"}")).andExpect(jsonPath("$.sizes[0].measurements").isEmpty());
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM product_sizes s JOIN saved_products p ON p.id=s.saved_product_id
                LEFT JOIN product_size_measurements m ON m.product_size_id=s.id WHERE p.member_id=? AND m.id IS NULL
                """, Integer.class, member)).isOne();
    }

    @Test void M06() throws Exception {
        save(top("{\"measurements\":{\"lengthCm\":0.1,\"hemWidthCm\":300}}"));
    }

    private void labels(String a, String b, int status) throws Exception {
        String sizes = """
                {"sizeLabel":"%s","measurements":{"lengthCm":55}},
                {"sizeLabel":"%s","measurements":{"lengthCm":60}}
                """.formatted(a, b);
        for (String api : List.of(COMPARE, API)) {
            var response = send(api, api.equals(API) ? top(sizes) : "{\"category\":\"TOP\",\"sizes\":[" + sizes + "]}")
                    .andExpect(status().is(status == 200 && api.equals(API) ? 201 : status));
            if (status == 409) response.andExpect(jsonPath("$.code").value("SIZE_LABEL_CONFLICT"))
                    .andExpect(jsonPath("$.errors[0].field").value("sizes[1].sizeLabel"));
        }
    }

    @Test void D01() throws Exception { labels("M", "M", 409); }
    @Test void D02() throws Exception { labels("M", " m ", 409); }

    @Test void D03() throws Exception {
        save(top("{},{\"sizeLabel\":\" \"},{\"sizeLabel\":\"Free\"}"))
                .andExpect(jsonPath("$.sizes[0].sizeLabel").value(nullValue()))
                .andExpect(jsonPath("$.sizes[1].sizeLabel").value(nullValue()))
                .andExpect(jsonPath("$.sizes[2].sizeLabel").value("Free"));
    }

    @Test void D04() throws Exception { labels("M · 숏", "M · 롱", 200); }
    @Test void D05() throws Exception {
        labels("M", "가".repeat(30), 200);
        labels("M", "가".repeat(31), 400);
    }

    private byte[] png() throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private MockPart image(byte[] bytes) {
        return new MockPart("image", "photo.png", bytes, MediaType.IMAGE_PNG);
    }

    private ResultActions upload(MockPart... images) throws Exception {
        var data = new MockPart("data", null, BAND.getBytes(UTF_8), MediaType.APPLICATION_JSON);
        var request = multipart(API).part(data);
        for (var image : images) request.part(image);
        return mvc.perform(request.with(as(member)).with(csrf().asHeader()));
    }

    private String savedImage() throws Exception {
        var response = upload(image(png())).andExpect(status().isCreated()).andReturn().getResponse();
        var saved = json.readTree(response.getContentAsByteArray());
        String path = API + "/" + saved.get("id").asLong() + "/image";
        assertThat(saved.get("imageUrl").asString()).isEqualTo(path);
        assertThat(saved.has("imageKey")).isFalse();
        return path;
    }

    @Test void I01() throws Exception {
        mvc.perform(get(savedImage()).with(as(member))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentType("image/png")).andExpect(content().bytes(png()));
    }

    @Test void I02() throws Exception {
        upload(image(new byte[5242881])).andExpect(status().is(413));
        assertThat(products()).isZero();
    }

    @Test void I03() throws Exception {
        upload(image(new byte[5])).andExpect(status().is(415));
        upload(new MockPart("image", "bad.jpg", png(), MediaType.IMAGE_JPEG)).andExpect(status().is(415));
    }

    @Test void I04() throws Exception {
        upload().andExpect(status().isBadRequest());
        upload(image(new byte[0])).andExpect(status().isBadRequest());
        upload(image(png()), image(png())).andExpect(status().isBadRequest());
    }

    @Test void I05() throws Exception {
        doAnswer(call -> {
            call.callRealMethod();
            throw new IOException("simulated upload failure");
        }).when(storage).save(anyString(), any());
        upload(image(png())).andExpect(status().isInternalServerError());
        assertThat(products()).isZero();
        assertThat(directory).isEmptyDirectory();
    }

    @Test void S01() throws Exception {
        mvc.perform(post(API).with(csrf().asHeader()).contentType("application/json").content(BASIC))
                .andExpect(status().isUnauthorized());
    }

    @Test void S02() throws Exception {
        mvc.perform(post(API).with(as(member)).contentType("application/json").content(BASIC))
                .andExpect(status().isForbidden());
    }

    @Test void S03() throws Exception {
        mvc.perform(get(savedImage()).with(as(member + 1))).andExpect(status().isNotFound());
        send(API, extra("memberId", "1")).andExpect(status().isBadRequest());
        db.update("UPDATE saved_products SET deleted_at=NOW() WHERE member_id=?", member);
        long id = db.queryForObject("SELECT id FROM saved_products WHERE member_id=?", Long.class, member);
        mvc.perform(get(API + "/" + id + "/image").with(as(member))).andExpect(status().isNotFound());
    }

    @Test void S04() throws Exception {
        send(API, top("{\"measurements\":{\"lengthCm\":60}},{\"measurements\":{\"lengthCm\":-1}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("sizes[1].measurements.lengthCm"));
        assertThat(products()).isZero();
    }

    @Test void S05() {
        var transaction = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> {
            try {
                savedImage();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            assertThat(products()).isOne();
            assertThat(directory).isNotEmptyDirectory();
            db.update("""
                    INSERT INTO product_sizes(saved_product_id, size_label, created_at, updated_at)
                    SELECT id, ' m ', NOW(), NOW() FROM saved_products WHERE member_id=?
                    """, member);
        })).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(products()).isZero();
        assertThat(directory).isEmptyDirectory();
    }
}
