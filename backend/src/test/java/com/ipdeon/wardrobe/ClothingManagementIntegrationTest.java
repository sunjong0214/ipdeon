package com.ipdeon.wardrobe;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import com.ipdeon.MySqlTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseAvailable")
class ClothingManagementIntegrationTest extends MySqlTest {
    private static final String LIST = "/api/v1/clothes";
    private static final String ITEM = LIST + "/{id}";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    private long member;
    private long other;
    private long top;
    private long bottom;

    @BeforeEach
    void prepare() {
        member = member();
        other = member();
        jdbc.update("""
                INSERT INTO clothes (member_id, name, category, brand, size_label, product_url, fit_status,
                    dissatisfaction_reason,
                    created_at, updated_at)
                VALUES (?, '회색 출근 니트', 'TOP', '입던', 'M', 'https://example.com/product/1', 'DISLIKE',
                    'TOO_BIG', '2025-01-01', '2025-01-01')
                """, member);
        jdbc.update("""
                INSERT INTO clothes (member_id, name, category,
                    created_at, updated_at)
                VALUES (?, '진청 데님', 'BOTTOM', '2025-01-02', '2025-01-02')
                """, member);
        top = id("TOP");
        bottom = id("BOTTOM");
        jdbc.update("""
                INSERT INTO clothing_measurements(clothing_id, part, method, value_cm)
                VALUES (?, 'LENGTH','LENGTH',66), (?, 'CHEST','FLAT',54.5), (?, 'SLEEVE','LENGTH',59),
                    (?, 'HEM','FLAT',50), (?, 'LENGTH','LENGTH',100), (?, 'WAIST','FLAT',39), (?, 'HEM','FLAT',20)
                """, top, top, top, top, bottom, bottom, bottom);
    }

    private long member() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO members (provider, provider_user_id, created_at, updated_at) VALUES ('GOOGLE',?,NOW(),NOW())", key);
        return jdbc.queryForObject("SELECT id FROM members WHERE provider_user_id = ?", Long.class, key);
    }

    private long id(String category) {
        return jdbc.queryForObject("SELECT id FROM clothes WHERE member_id=? AND category=?", Long.class, member, category);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM clothing_measurements WHERE clothing_id IN (?,?)", top, bottom);
        jdbc.update("DELETE FROM clothes WHERE member_id IN (?,?)", member, other);
        jdbc.update("DELETE FROM members WHERE id IN (?,?)", member, other);
    }

    private RequestPostProcessor as(long owner) {
        return oauth2Login().attributes(attributes -> attributes.put("memberId", owner));
    }

    private Map<String, Object> row(long id) {
        var parent = jdbc.queryForMap("SELECT * FROM clothes WHERE id=?", id);
        parent.put("parts", jdbc.queryForList("SELECT * FROM clothing_measurements WHERE clothing_id=? ORDER BY id", id));
        return parent;
    }

    private ResultActions detail(long id) throws Exception {
        return mvc.perform(get(ITEM, id).with(as(member)));
    }

    private ResultActions change(long id, String body) throws Exception {
        return mvc.perform(patch(ITEM, id).with(as(member)).with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions remove(long id) throws Exception {
        return mvc.perform(delete(ITEM, id).with(as(member)).with(csrf().asHeader()));
    }

    private ResultActions saved(long id, String body) throws Exception {
        var response = change(id, body).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        return detail(id).andExpect(status().isOk()).andExpect(content().json(
                response.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8),
                JsonCompareMode.STRICT));
    }

    @Test
    void detailsArePrivateAndReadOnly() throws Exception {
        var before = row(top);
        detail(top).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                    {"id":%d,"name":"회색 출근 니트","category":"TOP","sizeLabel":"M","brand":"입던",
                     "productUrl":"https://example.com/product/1","imageUrl":null,"fitStatus":"DISLIKE",
                     "dissatisfactionReason":"TOO_BIG",
                     "measurements":{"lengthCm":66,"chestWidthCm":54.5,"sleeveLengthCm":59,"hemWidthCm":50}}
                    """.formatted(top), JsonCompareMode.STRICT));
        detail(bottom).andExpect(content().json("""
                    {"id":%d,"name":"진청 데님","category":"BOTTOM","brand":null,"sizeLabel":null,
                     "productUrl":null,"imageUrl":null,"fitStatus":"UNRATED","dissatisfactionReason":null,
                     "measurements":{"lengthCm":100,"waistWidthCm":39,"hemWidthCm":20}}
                    """.formatted(bottom), JsonCompareMode.STRICT));
        saved(top, "{}");
        saved(top, "{\"measurements\":{}}");
        assertThat(row(top)).isEqualTo(before);
    }

    @Test
    void partialChangePreservesOtherFieldsAndMovesItemFirst() throws Exception {
        var before = row(top);
        saved(top, "{\"name\":\"겨울 니트\"}").andExpect(jsonPath("$.name").value("겨울 니트"))
                .andExpect(jsonPath("$.fitStatus").value("DISLIKE"))
                .andExpect(jsonPath("$.dissatisfactionReason").value("TOO_BIG"));
        var after = row(top);
        assertThat(jdbc.queryForObject("SELECT updated_at > created_at FROM clothes WHERE id=?", Boolean.class, top)).isTrue();
        assertThat(after).containsAllEntriesOf(withoutChange(before, "name", "updated_at"));
        mvc.perform(get(LIST).with(as(member))).andExpect(jsonPath("$.items[0].id").value(top));
        saved(top, "{\"sizeLabel\":\"L\"}").andExpect(jsonPath("$.brand").value("입던"));
        saved(top, "{\"brand\":\"새 브랜드\"}").andExpect(jsonPath("$.brand").value("새 브랜드"));
        for (String key : new String[]{"brand", "sizeLabel", "productUrl"}) {
            saved(top, "{\"%s\":null}".formatted(key)).andExpect(jsonPath("$." + key).value(nullValue()));
        }
    }

    private static Map<String, Object> withoutChange(Map<String, Object> row, String... changed) {
        for (String field : changed) row.remove(field);
        return row;
    }

    @Test
    void onlyChangedPartsAreWrittenAndMeasurementOnlyChangesMoveTheItemFirst() throws Exception {
        var before = row(top);
        saved(top, "{\"measurements\":{\"lengthCm\":66}}");
        assertThat(row(top)).isEqualTo(before);
        mvc.perform(get(LIST).with(as(member))).andExpect(jsonPath("$.items[0].id").value(bottom));

        var ids = jdbc.queryForList("SELECT id FROM clothing_measurements WHERE clothing_id=? ORDER BY id", Long.class, top);
        saved(top, "{\"measurements\":{\"shoulderWidthCm\":45,\"chestWidthCm\":56}}")
                .andExpect(jsonPath("$.measurements.shoulderWidthCm").value(45.0))
                .andExpect(jsonPath("$.measurements.chestWidthCm").value(56.0));
        assertThat(jdbc.queryForList("SELECT id FROM clothing_measurements WHERE clothing_id=? ORDER BY id", Long.class, top))
                .hasSize(5).containsAll(ids);
        assertThat(row(top).get("updated_at")).isNotEqualTo(before.get("updated_at"));
        mvc.perform(get(LIST).with(as(member))).andExpect(jsonPath("$.items[0].id").value(top));
    }

    @Test
    void rollingBackAfterFlushRestoresParentAndMeasurements(@Autowired jakarta.persistence.EntityManager em)
            throws Exception {
        var before = row(top);
        var tx = transactions.getTransaction(new DefaultTransactionDefinition());
        try {
            change(top, "{\"measurements\":{\"sleeveLengthCm\":null,\"chestWidthCm\":56}}")
                    .andExpect(status().isOk());
            em.flush();
            assertThat(row(top).get("parts")).isNotEqualTo(before.get("parts"));
            assertThat(row(top).get("updated_at")).isNotEqualTo(before.get("updated_at"));
        } finally {
            transactions.rollback(tx);
        }
        assertThat(row(top)).isEqualTo(before);
    }

    @Test
    void measurementChangesArePerPart() throws Exception {
        for (String value : new String[]{"0.1", "300.0", "56"}) {
            saved(top, "{\"measurements\":{\"chestWidthCm\":" + value + "}}")
                    .andExpect(jsonPath("$.measurements.chestWidthCm").value(Double.valueOf(value)))
                    .andExpect(jsonPath("$.measurements.length()").value(4));
        }
        saved(top, "{\"measurements\":{\"sleeveLengthCm\":null}}")
                .andExpect(jsonPath("$.measurements.sleeveLengthCm").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.measurements.length()").value(3));
        saved(top, """
                {"measurements":{"lengthCm":null,"chestWidthCm":null,"hemWidthCm":null}}
                """).andExpect(jsonPath("$.measurements").isEmpty());
        assertThat(row(top).get("parts")).isEqualTo(java.util.List.of());
        saved(top, "{\"sizeLabel\":\"L\"}").andExpect(jsonPath("$.measurements").isEmpty());
    }

    @Test
    void categoryChangeClearsAllPartsIncludingSharedOnes() throws Exception {
        saved(top, "{\"category\":\"TOP\"}").andExpect(jsonPath("$.measurements.length()").value(4));
        saved(top, "{\"category\":\"BOTTOM\"}").andExpect(jsonPath("$.measurements").isEmpty())
                .andExpect(jsonPath("$.sizeLabel").value("M"));
        assertThat(row(top).get("parts")).isEqualTo(java.util.List.of());
        saved(bottom, """
                {"category":"TOP","measurements":{"chestWidthCm":54}}
                """).andExpect(jsonPath("$.measurements.length()").value(1))
                .andExpect(jsonPath("$.measurements.chestWidthCm").value(54.0));
        saved(bottom, """
                {"category":"BOTTOM","measurements":{"waistWidthCm":39}}
                """).andExpect(jsonPath("$.measurements.length()").value(1))
                .andExpect(jsonPath("$.measurements.waistWidthCm").value(39.0));
        saved(bottom, "{\"measurements\":{\"lengthCm\":99,\"hemWidthCm\":20}}");
        saved(bottom, "{\"category\":\"TOP\",\"measurements\":{\"lengthCm\":65}}")
                .andExpect(jsonPath("$.measurements.length()").value(1))
                .andExpect(jsonPath("$.measurements.lengthCm").value(65.0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"LIKE", "UNRATED"})
    void reasonFollowsFinalRating(String rating) throws Exception {
        saved(top, "{\"dissatisfactionReason\":\"TOO_SMALL\"}")
                .andExpect(jsonPath("$.dissatisfactionReason").value("TOO_SMALL"));
        saved(top, "{\"dissatisfactionReason\":null}").andExpect(jsonPath("$.fitStatus").value("DISLIKE"))
                .andExpect(jsonPath("$.dissatisfactionReason").value(nullValue()));
        saved(top, "{\"dissatisfactionReason\":\"TOO_BIG\"}");
        saved(top, "{\"fitStatus\":\"" + rating + "\"}").andExpect(jsonPath("$.fitStatus").value(rating))
                .andExpect(jsonPath("$.dissatisfactionReason").value(nullValue()));
        change(top, "{\"dissatisfactionReason\":\"TOO_BIG\"}").andExpect(status().isBadRequest());
        detail(top).andExpect(jsonPath("$.dissatisfactionReason").value(nullValue()));
    }

    static Stream<Arguments> invalidInputs() {
        return Stream.of(
                arguments("name", "null"), arguments("name", "\"\""), arguments("name", "\"   \""),
                arguments("category", "null"), arguments("category", "\"OUTER\""), arguments("category", "1"),
                arguments("name", "\"" + "옷".repeat(101) + "\""),
                arguments("brand", "\"" + "가".repeat(101) + "\""),
                arguments("sizeLabel", "\"" + "M".repeat(31) + "\""),
                arguments("productUrl", "\"ftp://example.com/a\""),
                arguments("productUrl", "\"https://example.com/" + "x".repeat(2029) + "\""),
                arguments("id", "14"), arguments("memberId", "1"),
                arguments("measurements", "null"),
                arguments("measurements", "{\"chestWidthCm\":0}"),
                arguments("measurements", "{\"chestWidthCm\":-1}"),
                arguments("measurements", "{\"chestWidthCm\":300.1}"),
                arguments("measurements", "{\"chestWidthCm\":54.55}"),
                arguments("measurements", "{\"chestWidthCm\":\"54\"}"),
                arguments("measurements", "{\"unknownCm\":30}"),
                arguments("measurements", "{\"waistWidthCm\":39}"),
                arguments("fitStatus", "null"), arguments("fitStatus", "\"UNKNOWN\""), arguments("fitStatus", "1"),
                arguments("dissatisfactionReason", "\"UNKNOWN\""), arguments("dissatisfactionReason", "1"));
    }

    @ParameterizedTest
    @MethodSource("invalidInputs")
    void rejectsInvalidPatchWithoutPartialWrite(String key, String value) throws Exception {
        var before = row(top);
        String extra = key.equals("name") ? "" : "\"name\":\"겨울 니트\",";
        change(top, "{%s\"%s\":%s}".formatted(extra, key, value)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value(org.hamcrest.Matchers.startsWith(key)));
        assertThat(row(top)).isEqualTo(before);
    }

    @Test
    void validatesMergedCategoryAndRating() throws Exception {
        var before = row(top);
        change(top, """
                {"category":"BOTTOM","measurements":{"chestWidthCm":56}}
                """).andExpect(status().isBadRequest());
        change(top, """
                {"fitStatus":"LIKE","dissatisfactionReason":"TOO_BIG"}
                """).andExpect(status().isBadRequest());
        change(bottom, "{\"measurements\":{\"shoulderWidthCm\":45}}").andExpect(status().isBadRequest());
        assertThat(row(top)).isEqualTo(before);
    }

    @Test
    void softDeleteExcludesTheItemAndIsNotRepeated() throws Exception {
        var before = row(top);
        var untouched = row(bottom);
        remove(top).andExpect(status().isNoContent()).andExpect(content().string(""));
        var deleted = row(top);
        assertThat(deleted.get("deleted_at")).isNotNull();
        assertThat(deleted.get("updated_at")).isNotEqualTo(before.get("updated_at"));
        assertThat(deleted).containsAllEntriesOf(withoutChange(before, "deleted_at", "updated_at"));
        assertThat(row(bottom)).isEqualTo(untouched);
        mvc.perform(get(LIST).with(as(member))).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(bottom));
        mvc.perform(get(LIST + "?category=TOP").with(as(member))).andExpect(jsonPath("$.items").isEmpty());
        detail(top).andExpect(status().isNotFound());
        change(top, "{\"name\":\"겨울 니트\"}").andExpect(status().isNotFound());
        remove(top).andExpect(status().isNotFound());
        assertThat(row(top)).isEqualTo(deleted);
        remove(bottom).andExpect(status().isNoContent());
        mvc.perform(get(LIST).with(as(member))).andExpect(content().json("{\"items\":[]}", JsonCompareMode.STRICT));
    }

    @Test
    void allInaccessibleTargetsReturnTheSameProblem() throws Exception {
        remove(top).andExpect(status().isNoContent());
        jdbc.update("UPDATE clothes SET member_id=? WHERE id=?", other, bottom);
        var before = row(bottom);
        String expected = null;
        for (long target : new long[]{top, bottom, Long.MAX_VALUE}) {
            for (var result : new ResultActions[]{detail(target), change(target, RENAME), change(target, "{}"), remove(target)}) {
                String body = result.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"))
                        .andExpect(jsonPath("$.detail").value("대상을 찾을 수 없어요."))
                        .andExpect(jsonPath("$.errors").isEmpty()).andReturn().getResponse().getContentAsString();
                if (expected == null) expected = body;
                assertThat(body).isEqualTo(expected);
            }
        }
        assertThat(row(bottom)).isEqualTo(before);
    }

    private static final String RENAME = "{\"name\":\"겨울 니트\"}";
    private static final String CHEST = "{\"measurements\":{\"chestWidthCm\":56}}";
    private static final String WAIST = "{\"measurements\":{\"waistWidthCm\":39}}";
    private static final String DELETE = "DELETE";

    static Stream<Arguments> concurrentRequests() {
        return Stream.of(
                arguments("CC-01", RENAME, CHEST, 200, 200),
                arguments("CC-02", "{\"measurements\":{\"chestWidthCm\":55}}", CHEST, 200, 200),
                arguments("CC-03", DELETE, RENAME, 204, 404),
                arguments("CC-04", RENAME, DELETE, 200, 204),
                arguments("CC-05", DELETE, DELETE, 204, 404),
                arguments("CC-06", RENAME, WAIST, 200, 200),
                arguments("CC-07", WAIST, RENAME, 400, 200),
                arguments("CC-08", "{\"category\":\"BOTTOM\"}", CHEST, 200, 400));
    }

    private int write(long target, String action) throws Exception {
        var result = DELETE.equals(action) ? remove(target) : change(target, action);
        return result.andReturn().getResponse().getStatus();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("concurrentRequests")
    void serializesWritesToOneActiveRow(String scenario, String first, String second,
                                        int firstStatus, int secondStatus) throws Exception {
        boolean different = scenario.equals("CC-06");
        if (different) jdbc.update("UPDATE clothing_measurements SET value_cm=37 WHERE clothing_id=? AND part='WAIST'", bottom);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // 첫 요청의 서비스 트랜잭션을 외부에서 열어 커밋 전까지 잠금을 유지한다.
            var transaction = transactions.getTransaction(new DefaultTransactionDefinition());
            try {
                assertThat(write(top, first)).isEqualTo(firstStatus);
                var started = new CountDownLatch(1);
                var concurrent = executor.submit(() -> {
                    started.countDown();
                    return write(different ? bottom : top, second);
                });
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                if (different) {
                    assertThat(concurrent.get(5, TimeUnit.SECONDS)).isEqualTo(secondStatus);
                } else {
                    assertThatThrownBy(() -> concurrent.get(200, TimeUnit.MILLISECONDS))
                            .isInstanceOf(TimeoutException.class);
                }
                if (firstStatus == 400) transactions.rollback(transaction);
                else transactions.commit(transaction);
                assertThat(concurrent.get(5, TimeUnit.SECONDS)).isEqualTo(secondStatus);
            } finally {
                if (!transaction.isCompleted()) transactions.rollback(transaction);
            }
        }
        var result = row(top);
        if (first.equals(RENAME) || scenario.equals("CC-07")) assertThat(result.get("name")).isEqualTo("겨울 니트");
        if (first.equals(DELETE) || second.equals(DELETE)) {
            assertThat(result.get("deleted_at")).isNotNull();
            detail(top).andExpect(status().isNotFound());
            if (first.equals(DELETE)) assertThat(result.get("name")).isEqualTo("회색 출근 니트");
        } else {
            assertThat(result.get("deleted_at")).isNull();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM clothing_measurements WHERE clothing_id=? AND part='WAIST'", Integer.class, top)).isZero();
            if (scenario.equals("CC-08")) {
                assertThat(result.get("category")).isEqualTo("BOTTOM");
                assertThat(result.get("parts")).isEqualTo(java.util.List.of());
            } else if (second.equals(CHEST)) {
                detail(top).andExpect(jsonPath("$.measurements.chestWidthCm").value(56.0));
            } else {
                detail(top).andExpect(jsonPath("$.measurements.chestWidthCm").value(54.5));
            }
            if (different) detail(bottom).andExpect(jsonPath("$.measurements.waistWidthCm").value(39.0));
        }
    }

    @Test
    void checksIdSessionAndCsrfBeforeMutation() throws Exception {
        var before = row(top);
        for (var value : new String[]{"0", "-1", "abc"}) {
            mvc.perform(get(ITEM, value).with(as(member))).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("clothingId"));
        }
        mvc.perform(get(ITEM, top)).andExpect(status().isUnauthorized());
        for (int mode = 0; mode < 3; mode++) {
            for (var request : new MockHttpServletRequestBuilder[]{
                    patch(ITEM, top).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"겨울 니트\"}"),
                    delete(ITEM, top)}) {
                if (mode > 0) request.with(as(member));
                if (mode == 2) request.with(csrf().useInvalidToken().asHeader());
                var result = mvc.perform(request);
                if (mode == 0) result.andExpect(status().isUnauthorized());
                else result.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("INVALID_CSRF"));
            }
        }
        assertThat(row(top)).isEqualTo(before);
    }
}
