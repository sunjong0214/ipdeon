package com.ipdeon.savedproduct;

import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.MySqlTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIf("databaseAvailable")
class ProductQueryIntegrationTest extends MySqlTest {
    static final String API = "/api/v1/saved-products";
    static final String VARIANTS = """
            {"sizeLabel":"M · 롱","measurements":{"lengthCm":103,"waistMinCm":32,"waistMaxCm":45}},
            {"sizeLabel":"M · 숏","measurements":{"lengthCm":98.5,"waistMinCm":32,"waistMaxCm":45}}
            """;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired EntityManagerFactory factory;
    @Autowired JsonMapper json;
    long owner;

    @BeforeEach void setup() {
        owner = member();
    }

    private long member() {
        db.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES('GOOGLE',?,NOW(),NOW())",
                UUID.randomUUID().toString());
        return db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private JsonNode save(long user, String body) throws Exception {
        var result = mvc.perform(post(API).with(oauth2Login().attributes(a -> a.put("memberId", user)))
                .with(csrf().asHeader()).contentType("application/json").content(body)).andExpect(status().isCreated());
        em.flush();
        em.clear();
        return parse(result);
    }

    private long pants(String sizes) throws Exception {
        return save(owner, "{\"name\":\"바지\",\"category\":\"BOTTOM\",\"sizes\":[" + sizes + "]}").get("id").asLong();
    }

    private long fullProduct() throws Exception {
        long id = save(owner, """
                {"name":"데님","category":"BOTTOM","brand":"입던","price":59000,
                 "productUrl":"https://example.com/item","sizes":[%s]}
                """.formatted(VARIANTS)).get("id").asLong();
        db.update("UPDATE saved_products SET image_key='private.png' WHERE id=?", id);
        return id;
    }

    private JsonNode parse(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private ResultActions read(String suffix) throws Exception {
        return mvc.perform(get(API + suffix).with(oauth2Login().attributes(a -> a.put("memberId", owner))));
    }

    private ResultActions list() throws Exception { return read("").andExpect(status().isOk()); }
    private ResultActions detail(long id) throws Exception { return read("/" + id).andExpect(status().isOk()); }

    @Test void L01() throws Exception {
        list().andExpect(content().json("{\"items\":[]}"));
    }

    @Test void L02() throws Exception {
        long first = pants("");
        long second = pants("");
        db.update("UPDATE saved_products SET updated_at='2026-01-01' WHERE id=?", second);
        db.update("UPDATE saved_products SET updated_at='2026-01-02' WHERE id=?", first);
        list().andExpect(jsonPath("$.items[0].id").value(first)).andExpect(jsonPath("$.items[1].id").value(second));
    }

    @Test void L03() throws Exception {
        long first = pants("");
        long second = pants("");
        db.update("UPDATE saved_products SET updated_at='2026-01-02' WHERE member_id=?", owner);
        list().andExpect(jsonPath("$.items[0].id").value(second)).andExpect(jsonPath("$.items[1].id").value(first));
    }

    @Test void L04() throws Exception {
        long id = fullProduct();
        list().andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].length()").value(7))
                .andExpect(jsonPath("$.items[0].id").value(id)).andExpect(jsonPath("$.items[0].name").value("데님"))
                .andExpect(jsonPath("$.items[0].brand").value("입던")).andExpect(jsonPath("$.items[0].price").value(59000))
                .andExpect(jsonPath("$.items[0].category").value("BOTTOM"))
                .andExpect(jsonPath("$.items[0].imageUrl").value(API + "/" + id + "/image"))
                .andExpect(jsonPath("$.items[0].sizeLabels[0]").value("M · 롱"))
                .andExpect(jsonPath("$.items[0].sizeLabels[1]").value("M · 숏"));
    }

    @Test void L05() throws Exception {
        pants("");
        list().andExpect(jsonPath("$.items[0].sizeLabels").isEmpty());
    }

    @Test void L06() throws Exception {
        pants("{},{},{\"sizeLabel\":\"Free\"}");
        list().andExpect(jsonPath("$.items[0].sizeLabels[0]").value(nullValue()))
                .andExpect(jsonPath("$.items[0].sizeLabels[1]").value(nullValue()))
                .andExpect(jsonPath("$.items[0].sizeLabels[2]").value("Free"));
    }

    @Test void D01() throws Exception {
        long id = fullProduct();
        detail(id).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.name").value("데님"))
                .andExpect(jsonPath("$.category").value("BOTTOM")).andExpect(jsonPath("$.brand").value("입던"))
                .andExpect(jsonPath("$.productUrl").value("https://example.com/item"))
                .andExpect(jsonPath("$.price").value(59000))
                .andExpect(jsonPath("$.imageUrl").value(API + "/" + id + "/image"))
                .andExpect(jsonPath("$.imageKey").doesNotExist());
    }

    @Test void D02() throws Exception {
        long free = save(owner, "{\"name\":\"니트\",\"category\":\"TOP\",\"price\":0}").get("id").asLong();
        detail(free).andExpect(jsonPath("$.price").value(0));
        detail(pants("")).andExpect(jsonPath("$.price").value(nullValue()));
    }

    private void roundTrip(String category, String measurements) throws Exception {
        var saved = save(owner, """
                {"name":"상품","category":"%s","sizes":[{"measurements":%s}]}
                """.formatted(category, measurements));
        var result = parse(detail(saved.get("id").asLong()));
        assertThat(result.at("/sizes/0/measurements").size()).isEqualTo(6);
        saved.at("/sizes/0/measurements").properties().forEach(field ->
                assertThat(result.at("/sizes/0/measurements").get(field.getKey()).decimalValue())
                        .isEqualByComparingTo(field.getValue().decimalValue()));
    }

    @Test void D03() throws Exception {
        roundTrip("TOP", """
                {"lengthCm":60,"hemWidthCm":44,"chestWidthCm":52,"shoulderWidthCm":41,"armholeCm":21,"sleeveLengthCm":59}
                """);
    }

    @Test void D04() throws Exception {
        roundTrip("BOTTOM", """
                {"lengthCm":105,"hemWidthCm":22,"waistWidthCm":38,"hipWidthCm":51,"thighWidthCm":30,"riseCm":25}
                """);
    }

    @Test void D05() throws Exception {
        detail(pants(VARIANTS)).andExpect(jsonPath("$.sizes[1].measurements.waistMinCm").value(32))
                .andExpect(jsonPath("$.sizes[1].measurements.waistMaxCm").value(45))
                .andExpect(jsonPath("$.sizes[1].measurements.waistWidthCm").doesNotExist())
                .andExpect(jsonPath("$.sizes[1].measurements.lengthCm").value(98.5));
    }

    @Test void D06() throws Exception {
        long id = pants(VARIANTS);
        var ids = db.queryForList("SELECT id FROM product_sizes WHERE saved_product_id=? ORDER BY id", Long.class, id);
        detail(id).andExpect(jsonPath("$.sizes.length()").value(2))
                .andExpect(jsonPath("$.sizes[0].id").value(ids.getFirst()))
                .andExpect(jsonPath("$.sizes[1].id").value(ids.getLast()))
                .andExpect(jsonPath("$.sizes[0].sizeLabel").value("M · 롱"))
                .andExpect(jsonPath("$.sizes[1].sizeLabel").value("M · 숏"))
                .andExpect(jsonPath("$.sizes[0].measurements.lengthCm").value(103))
                .andExpect(jsonPath("$.sizes[1].measurements.lengthCm").value(98.5));
    }

    @Test void D07() throws Exception {
        detail(pants("{\"sizeLabel\":\"L\"},{\"measurements\":{\"lengthCm\":100}}"))
                .andExpect(jsonPath("$.sizes[0].measurements").isEmpty())
                .andExpect(jsonPath("$.sizes[1].sizeLabel").value(nullValue()))
                .andExpect(jsonPath("$.sizes[1].measurements.lengthCm").value(100));
    }

    @Test void D08() throws Exception {
        detail(pants("")).andExpect(jsonPath("$.sizes").isEmpty()).andExpect(jsonPath("$.brand").value(nullValue()))
                .andExpect(jsonPath("$.imageUrl").value(nullValue())).andExpect(jsonPath("$.productUrl").value(nullValue()));
    }

    @Test void S01() throws Exception {
        for (String path : new String[]{API, API + "/1"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    private long deleted() throws Exception {
        long id = pants(VARIANTS);
        db.update("UPDATE saved_products SET deleted_at=NOW() WHERE id=?", id);
        return id;
    }

    private long other() throws Exception {
        return save(member(), "{\"name\":\"비공개\",\"category\":\"TOP\"}").get("id").asLong();
    }

    @Test void S02() throws Exception {
        long mine = pants("");
        other();
        deleted();
        list().andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].id").value(mine));
    }

    private void missing(long id) throws Exception {
        read("/" + id).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value(API)).andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test void S03() throws Exception { missing(other()); }
    @Test void S04() throws Exception { missing(deleted()); }
    @Test void S05() throws Exception { missing(Long.MAX_VALUE); }

    @Test void S06() throws Exception {
        for (String id : new String[]{"0", "-2", "abc"}) {
            read("/" + id).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
    }

    private void singleQuery(String suffix) throws Exception {
        var stats = factory.unwrap(SessionFactory.class).getStatistics();
        boolean original = stats.isStatisticsEnabled();
        stats.setStatisticsEnabled(true);
        try {
            long before = stats.getPrepareStatementCount();
            read(suffix).andExpect(status().isOk());
            assertThat(stats.getPrepareStatementCount() - before).isEqualTo(1);
        } finally {
            stats.setStatisticsEnabled(original);
        }
    }

    @Test void Q01() throws Exception {
        singleQuery("");
        for (int i = 0; i < 5; i++) pants(VARIANTS);
        singleQuery("");
    }

    @Test void Q02() throws Exception {
        singleQuery("/" + pants(""));
        singleQuery("/" + pants(VARIANTS));
    }

    @Test void Q03() throws Exception {
        long id = pants(VARIANTS);
        String sql = """
                SELECT p.updated_at AS product_time, s.updated_at AS size_time FROM saved_products p
                JOIN product_sizes s ON p.id=s.saved_product_id WHERE p.id=? ORDER BY s.id
                """;
        var before = db.queryForList(sql, id);
        list().andExpect(header().string("Cache-Control", "no-store"));
        detail(id).andExpect(header().string("Cache-Control", "no-store"));
        assertThat(db.queryForList(sql, id)).isEqualTo(before);
    }

    @Test void Q04() throws Exception {
        long first = pants(VARIANTS);
        long second = pants(VARIANTS.replace("103", "111"));
        detail(first).andExpect(jsonPath("$.sizes[0].measurements.lengthCm").value(103));
        detail(second).andExpect(jsonPath("$.sizes[0].measurements.lengthCm").value(111));
    }
}
