package com.ipdeon.comparison;

import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.MySqlTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIf("databaseAvailable")
class SavedComparisonIntegrationTest extends MySqlTest {
    private static final String API = "/api/v1/comparisons";
    private static final String PRODUCTS = "/api/v1/saved-products";
    private static final String CLOTHES = "/api/v1/clothes";
    private static final String SIZES = """
            [{"sizeLabel":"M","measurements":{"lengthCm":98}},{"sizeLabel":"L","measurements":{"lengthCm":103}}]
            """;
    private static final String BAND = """
            [{"measurements":{"waistMinCm":32,"waistMaxCm":45}}]
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired EntityManager em;
    @Autowired JsonMapper json;
    long owner, product, m, l;

    @BeforeEach void setup() throws Exception {
        owner = member();
        var saved = save(owner, "BOTTOM", SIZES);
        product = saved.get("id").asLong();
        m = saved.at("/sizes/0/id").asLong();
        l = saved.at("/sizes/1/id").asLong();
    }

    private long member() {
        db.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES('GOOGLE',?,NOW(),NOW())",
                UUID.randomUUID().toString());
        return db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private ResultActions send(long user, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(oauth2Login().attributes(a -> a.put("memberId", user)))
                .with(csrf().asHeader()).contentType("application/json").content(body));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode save(long user, String category, String sizes) throws Exception {
        return body(send(user, post(PRODUCTS), """
                {"name":"상품","category":"%s","sizes":%s}
                """.formatted(category, sizes)).andExpect(status().isCreated()));
    }

    private long clothing(long user, String category, String fields) throws Exception {
        return body(send(user, post(CLOTHES), """
                {"name":"내 옷","category":"%s","measurements":{%s}}
                """.formatted(category, fields)).andExpect(status().isCreated())).get("id").asLong();
    }

    private long length(double cm) throws Exception {
        return clothing(owner, "BOTTOM", "\"lengthCm\":" + cm);
    }

    private ResultActions request(String input) throws Exception {
        em.flush();
        em.clear();
        return send(owner, post(API), input);
    }

    private String saved(long id, Long reference) {
        return "{\"savedProductId\":" + id + (reference == null ? "" : ",\"referenceClothingId\":" + reference) + "}";
    }

    private ResultActions compare(long id, Long reference) throws Exception {
        return request(saved(id, reference)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    private ResultActions auto() throws Exception { return compare(product, null); }

    private void edit(String path, String changes) throws Exception {
        send(owner, patch(path), changes).andExpect(status().isOk());
    }

    private void missing(String input) throws Exception {
        request(input).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value(API)).andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test void A01() throws Exception {
        long a = length(98), b = length(103);
        auto().andExpect(jsonPath("$.mode").value("AUTO"))
                .andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(a))
                .andExpect(jsonPath("$.results[1].matches[0].clothing.id").value(b))
                .andExpect(jsonPath("$.recommendedIndexes").isEmpty());
    }

    @Test void A02() throws Exception {
        auto().andExpect(jsonPath("$.results[0].sizeId").value(m))
                .andExpect(jsonPath("$.results[0].sizeIndex").value(0))
                .andExpect(jsonPath("$.results[0].measurements.lengthCm").value(98))
                .andExpect(jsonPath("$.results[1].sizeId").value(l))
                .andExpect(jsonPath("$.results[1].sizeIndex").value(1))
                .andExpect(jsonPath("$.results[1].measurements.lengthCm").value(103));
    }

    @Test void A03() throws Exception {
        length(98);
        long top = clothing(owner, "TOP", "\"lengthCm\":100");
        long id = save(owner, "TOP", SIZES).get("id").asLong();
        compare(id, null).andExpect(jsonPath("$.category").value("TOP"))
                .andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(top));
    }

    @Test void A04() throws Exception {
        var p = save(owner, "BOTTOM", "[{},{},{\"sizeLabel\":\"Free\"}]");
        var result = compare(p.get("id").asLong(), null);
        for (int i = 0; i < 3; i++) {
            result.andExpect(jsonPath("$.results[" + i + "].sizeId").value(p.get("sizes").get(i).get("id").asLong()));
        }
        result.andExpect(jsonPath("$.results[0].sizeLabel").value(nullValue()))
                .andExpect(jsonPath("$.results[1].sizeLabel").value(nullValue()))
                .andExpect(jsonPath("$.results[2].sizeLabel").value("Free"));
    }

    @Test void A05() throws Exception {
        length(100);
        auto().andExpect(jsonPath("$.results[0].matches[0].differences.lengthCm").value(-2))
                .andExpect(jsonPath("$.results[0].matches[0].meanDifferenceCm").value(2))
                .andExpect(jsonPath("$.results[0].matches[0].comparedCount").value(1));
    }

    @Test void R01() throws Exception {
        compare(product, length(98)).andExpect(jsonPath("$.mode").value("REFERENCE"))
                .andExpect(jsonPath("$.recommendedIndexes").value(contains(0)));
    }

    @Test void R02() throws Exception {
        long a = length(98), b = length(103);
        compare(product, a).andExpect(jsonPath("$.recommendedIndexes").value(contains(0)));
        compare(product, b).andExpect(jsonPath("$.recommendedIndexes").value(contains(1)))
                .andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(b))
                .andExpect(jsonPath("$.results[1].matches[0].clothing.id").value(b));
    }

    @Test void R03() throws Exception {
        compare(product, length(98));
        auto().andExpect(jsonPath("$.mode").value("AUTO")).andExpect(jsonPath("$.recommendedIndexes").isEmpty());
    }

    @Test void R04() throws Exception {
        var p = save(owner, "BOTTOM", "[{},{\"sizeLabel\":\"M\",\"measurements\":{\"lengthCm\":98}}]");
        compare(p.get("id").asLong(), length(98)).andExpect(jsonPath("$.results[0].status").value("NO_INPUT"))
                .andExpect(jsonPath("$.recommendedIndexes").value(contains(1)));
    }

    @Test void L01() throws Exception {
        long a = length(98), b = length(103);
        auto().andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(a));
        edit(PRODUCTS + "/" + product, "{\"sizes\":[{\"id\":" + m + ",\"measurements\":{\"lengthCm\":105}}]}");
        auto().andExpect(jsonPath("$.results[0].measurements.lengthCm").value(105))
                .andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(b));
    }

    @Test void L02() throws Exception {
        edit(PRODUCTS + "/" + product, "{\"deletedSizeIds\":[" + m + "],\"sizes\":[{\"sizeLabel\":\"XL\"}]}");
        auto().andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].sizeId").value(l))
                .andExpect(jsonPath("$.results[1].sizeLabel").value("XL"));
    }

    @Test void L03() throws Exception {
        long a = length(98);
        auto().andExpect(jsonPath("$.results[1].matches[0].clothing.id").value(a));
        long b = length(103);
        auto().andExpect(jsonPath("$.results[1].matches[0].clothing.id").value(b));
        edit(CLOTHES + "/" + b, "{\"measurements\":{\"lengthCm\":115}}");
        auto().andExpect(jsonPath("$.results[1].matches[0].clothing.id").value(a));
    }

    @Test void L04() throws Exception {
        long a = length(98), b = length(103);
        auto().andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(a));
        send(owner, delete(CLOTHES + "/" + a), "").andExpect(status().isNoContent());
        auto().andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(b));
    }

    @Test void E01() throws Exception {
        long id = save(owner, "BOTTOM", BAND).get("id").asLong();
        compare(id, clothing(owner, "BOTTOM", "\"waistWidthCm\":38"))
                .andExpect(jsonPath("$.results[0].status").value("RANGE_ONLY"))
                .andExpect(jsonPath("$.results[0].rangeNotices[0].waistRange.status").value("INCLUDED"))
                .andExpect(jsonPath("$.recommendedIndexes").isEmpty());
    }

    @Test void E02() throws Exception {
        long id = save(owner, "BOTTOM", BAND).get("id").asLong();
        compare(id, clothing(owner, "BOTTOM", "\"waistMinCm\":30,\"waistMaxCm\":43"))
                .andExpect(jsonPath("$.results[0].matches[0].waistRange.status").value("OVERLAP"))
                .andExpect(jsonPath("$.results[0].matches[0].comparedCount").value(1))
                .andExpect(jsonPath("$.results[0].matches[0].meanDifferenceCm").value(2));
    }

    @Test void E03() throws Exception {
        compare(product, length(100.5)).andExpect(jsonPath("$.recommendedIndexes").value(contains(0, 1)));
    }

    @Test void E04() throws Exception {
        auto().andExpect(jsonPath("$.results[0].status").value("NO_CLOTHES"));
        clothing(owner, "BOTTOM", "\"waistWidthCm\":38");
        auto().andExpect(jsonPath("$.results[0].status").value("NO_COMMON_MEASUREMENTS"));
    }

    @Test void E05() throws Exception {
        edit(PRODUCTS + "/" + product, "{\"deletedSizeIds\":[" + m + "," + l + "]}");
        for (Long ref : new Long[]{null, length(98)}) {
            compare(product, ref).andExpect(jsonPath("$.results").isEmpty())
                    .andExpect(jsonPath("$.recommendedIndexes").isEmpty());
        }
    }

    @Test void S01() throws Exception {
        var input = saved(product, null);
        mvc.perform(post(API).with(csrf().asHeader()).contentType("application/json").content(input))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(API).with(oauth2Login().attributes(a -> a.put("memberId", owner)))
                .contentType("application/json").content(input)).andExpect(status().isForbidden());
    }

    @Test void S02() throws Exception {
        long other = save(member(), "BOTTOM", SIZES).get("id").asLong();
        long ref = length(98);
        send(owner, delete(PRODUCTS + "/" + product), "").andExpect(status().isNoContent());
        missing(saved(other, null));
        missing(saved(product, ref));
        missing(saved(Long.MAX_VALUE, null));
    }

    @Test void S03() throws Exception {
        long other = clothing(member(), "BOTTOM", "\"lengthCm\":98");
        long ref = length(98);
        send(owner, delete(CLOTHES + "/" + ref), "").andExpect(status().isNoContent());
        for (long id : new long[]{other, ref, Long.MAX_VALUE}) missing(saved(product, id));
    }

    @Test void S04() throws Exception {
        request(saved(product, clothing(owner, "TOP", "\"lengthCm\":98")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test void S05() throws Exception {
        for (var part : List.of("\"category\":\"BOTTOM\"", "\"sizes\":[]", "\"category\":null", "\"sizes\":null",
                "\"category\":\"BOTTOM\",\"sizes\":[{}]", "\"sizeId\":1")) {
            request("{\"savedProductId\":" + product + "," + part + "}").andExpect(status().isBadRequest());
        }
        request("{\"referenceClothingId\":1}").andExpect(status().isBadRequest());
    }

    @Test void S06() throws Exception {
        for (var id : List.of("null", "0", "-1", "\"3\"", "1.2", "true", "9223372036854775808")) {
            request("{\"savedProductId\":" + id + "}").andExpect(status().isBadRequest());
            request("{\"savedProductId\":" + product + ",\"referenceClothingId\":" + id + "}")
                    .andExpect(status().isBadRequest());
        }
    }

    @Test void Q01() throws Exception {
        var ref = length(98);
        String times = """
                SELECT p.updated_at AS product_time, s.updated_at AS size_time, c.updated_at AS clothing_time
                FROM saved_products p JOIN product_sizes s ON s.saved_product_id=p.id
                JOIN clothes c ON c.member_id=p.member_id WHERE p.id=? ORDER BY s.id
                """;
        em.flush();
        var before = db.queryForList(times, product);
        var stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        boolean enabled = stats.isStatisticsEnabled();
        stats.setStatisticsEnabled(true);
        try {
            long writes = stats.getEntityInsertCount() + stats.getEntityUpdateCount() + stats.getEntityDeleteCount();
            auto();
            compare(product, ref);
            em.flush();
            assertThat(stats.getEntityInsertCount() + stats.getEntityUpdateCount() + stats.getEntityDeleteCount())
                    .isEqualTo(writes);
            assertThat(db.queryForList(times, product)).isEqualTo(before);
        } finally {
            stats.setStatisticsEnabled(enabled);
        }
    }

    @Test void Q02() throws Exception {
        long a = length(98);
        length(103);
        for (Long ref : new Long[]{null, a}) {
            var direct = request("{\"category\":\"BOTTOM\",\"sizes\":" + SIZES
                    + (ref == null ? "" : ",\"referenceClothingId\":" + ref) + "}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.results[0].sizeId").value(nullValue()));
            var expected = body(direct);
            var actual = body(compare(product, ref));
            for (String field : List.of("category", "mode", "recommendedIndexes")) {
                assertThat(actual.get(field)).isEqualTo(expected.get(field));
            }
            for (int i = 0; i < 2; i++) {
                var row = actual.get("results").get(i);
                var input = expected.get("results").get(i);
                assertThat(input.get("sizeId").isNull()).isTrue();
                for (String field : List.of("sizeIndex", "sizeLabel", "status", "matches", "rangeNotices")) {
                    assertThat(row.get(field)).isEqualTo(input.get(field));
                }
                assertThat(row.at("/measurements/lengthCm").asDouble())
                        .isEqualTo(input.at("/measurements/lengthCm").asDouble());
            }
        }
    }

    @Test void Q03() throws Exception {
        request("{\"category\":\"BOTTOM\",\"sizes\":[]}").andExpect(status().isBadRequest());
        request("""
                {"category":"BOTTOM","sizes":[{"sizeLabel":"M"},{"sizeLabel":" m "}]}
                """).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SIZE_LABEL_CONFLICT"));
    }
}
