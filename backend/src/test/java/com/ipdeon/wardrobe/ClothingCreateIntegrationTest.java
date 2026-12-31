package com.ipdeon.wardrobe;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.MySqlTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIf("databaseAvailable")
class ClothingCreateIntegrationTest extends MySqlTest {
    private static final String PATH = "/api/v1/clothes";
    private static final String TOP = """
            {"name":"회색 출근 니트","category":"TOP"}
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    private long member;
    private long other;

    @BeforeEach
    void members() {
        member = addMember();
        other = addMember();
    }

    private long addMember() {
        jdbc.update("""
                INSERT INTO members (provider, provider_user_id, created_at, updated_at)
                VALUES ('GOOGLE', ?, NOW(), NOW())
                """, UUID.randomUUID().toString());
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private RequestPostProcessor as(long id) {
        return oauth2Login().attributes(attributes -> attributes.put("memberId", id));
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post(PATH).with(as(member)).with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @ParameterizedTest
    @ValueSource(strings = {"TOP", "BOTTOM"})
    void restoresAllSixPartsFromStorage(String category, @Autowired jakarta.persistence.EntityManager em) throws Exception {
        String parts = category.equals("TOP")
                ? "\"shoulderWidthCm\":45,\"chestWidthCm\":54.5,\"sleeveLengthCm\":60,\"armholeCm\":22"
                : "\"waistWidthCm\":39,\"hipWidthCm\":52,\"thighWidthCm\":31,\"riseCm\":28";
        String measurements = "{\"lengthCm\":70,\"hemWidthCm\":50," + parts + "}";
        create("""
                {"name":"옷","category":"%s","measurements":%s}
                """.formatted(category, measurements)).andExpect(status().isCreated());
        em.flush();
        em.clear();
        long id = jdbc.queryForObject("SELECT id FROM clothes WHERE member_id=?", Long.class, member);
        mvc.perform(get(PATH + "/" + id).with(as(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$.measurements.length()").value(6))
                .andExpect(content().json("{\"measurements\":" + measurements + "}"));
    }

    private void assertNoRows() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM clothes WHERE member_id IN (?, ?)",
                Integer.class, member, other)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"TOP", "BOTTOM"})
    void createsFromNameAndCategoryWithDefaults(String category) throws Exception {
        var result = create(TOP.replace("TOP", category)).andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"));
        long id = jdbc.queryForObject("SELECT id FROM clothes WHERE member_id = ?", Long.class, member);
        result.andExpect(header().string("Location", PATH + "/" + id))
                .andExpect(content().json("""
                        {"id":%d,"name":"회색 출근 니트","category":"%s","brand":null,"sizeLabel":null,
                         "productUrl":null,"measurements":{},"fitStatus":"UNRATED","dissatisfactionReason":null,
                         "imageUrl":null}
                        """.formatted(id, category), JsonCompareMode.STRICT));
    }

    @Test
    void savesMeasurementsAndFitOnlyForCurrentMemberAndRefreshesOrdering() throws Exception {
        create("""
                {"name":"진청 데님","category":"BOTTOM","sizeLabel":"  ","fitStatus":"LIKE",
                 "measurements":{"waistWidthCm":39,"hipWidthCm":50,"thighWidthCm":31,"riseCm":25}}
                """).andExpect(status().isCreated()).andExpect(jsonPath("$.sizeLabel").value(org.hamcrest.Matchers.nullValue()));
        var result = create("""
                {"name":"회색 출근 니트","category":"TOP","brand":"입던","sizeLabel":"Free",
                 "productUrl":"https://example.org/item","fitStatus":"DISLIKE","dissatisfactionReason":"TOO_BIG",
                 "measurements":{"chestWidthCm":54.5}}
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.dissatisfactionReason").value("TOO_BIG"))
                .andExpect(jsonPath("$.measurements.length()").value(1));
        long id = json.readTree(result.andReturn().getResponse().getContentAsByteArray()).get("id").asLong();
        assertThat(jdbc.queryForMap("""
                SELECT brand, size_label, product_url, dissatisfaction_reason FROM clothes WHERE id = ? AND member_id = ?
                """, id, member)).containsAllEntriesOf(Map.of("brand", "입던", "size_label", "Free",
                        "product_url", "https://example.org/item", "dissatisfaction_reason", "TOO_BIG"));
        mvc.perform(get(PATH).with(as(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id))
                .andExpect(jsonPath("$.items[0].fitStatus").value("DISLIKE"))
                .andExpect(jsonPath("$.items[0].measurements.chestWidthCm").value(54.5))
                .andExpect(jsonPath("$.items[1].measurements.length()").value(4))
                .andExpect(jsonPath("$.items[1].fitStatus").value("LIKE"));
        mvc.perform(get(PATH).with(as(other))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void savesBothBoundariesAndAllowsDislikeWithoutReason() throws Exception {
        create("""
                {"name":"니트","category":"TOP","fitStatus":"DISLIKE",
                 "measurements":{"lengthCm":300.0,"armholeCm":0.1,"sleeveLengthCm":60,"shoulderWidthCm":38,"hemWidthCm":46}}
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fitStatus").value("DISLIKE"))
                .andExpect(jsonPath("$.dissatisfactionReason").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get(PATH).with(as(member))).andExpect(jsonPath("$.items[0].measurements.length()").value(5))
                .andExpect(jsonPath("$.items[0].measurements.armholeCm").value(0.1))
                .andExpect(jsonPath("$.items[0].measurements.lengthCm").value(300.0));
    }

    static Stream<Arguments> invalidInputs() {
        return Stream.of(
                arguments("name", "{\"category\":\"TOP\"}"),
                arguments("name", TOP.replace("회색 출근 니트", " ")),
                arguments("name", TOP.replace("회색 출근 니트", "가".repeat(101))),
                arguments("category", "{\"name\":\"옷\"}"),
                arguments("category", TOP.replace("TOP", "OUTER")),
                arguments("category", "{\"name\":\"옷\",\"category\":0}"),
                arguments("brand", withField("brand", "가".repeat(101))),
                arguments("sizeLabel", withField("sizeLabel", "L".repeat(31))),
                arguments("productUrl", withField("productUrl", "https://")),
                arguments("productUrl", withField("productUrl", "ftp://example.org")),
                arguments("productUrl", withField("productUrl", "https://example.org/" + "x".repeat(2048))),
                arguments("measurements.waistWidthCm", measured("TOP", "waistWidthCm", "39")),
                arguments("measurements.shoulderWidthCm", measured("BOTTOM", "shoulderWidthCm", "45")),
                arguments("measurements.unknown", measured("TOP", "unknown", "42")),
                arguments("measurements.chestWidthCm", measured("TOP", "chestWidthCm", "54.55")),
                arguments("measurements.chestWidthCm", measured("TOP", "chestWidthCm", "\"54\"")),
                arguments("fitStatus", withField("fitStatus", "GOOD")),
                arguments("fitStatus", "{\"name\":\"옷\",\"category\":\"TOP\",\"fitStatus\":1}"),
                arguments("dissatisfactionReason", withField("dissatisfactionReason", "UNKNOWN")),
                arguments("dissatisfactionReason", """
                        {"name":"옷","category":"TOP","fitStatus":"DISLIKE","dissatisfactionReason":0}
                        """),
                arguments("dissatisfactionReason", withField("dissatisfactionReason", "TOO_BIG")),
                arguments("dissatisfactionReason", """
                        {"name":"옷","category":"TOP","fitStatus":"LIKE","dissatisfactionReason":"TOO_BIG"}
                        """));
    }

    private static String withField(String key, String value) {
        return """
                {"name":"옷","category":"TOP","%s":"%s"}
                """.formatted(key, value);
    }

    private static String measured(String category, String key, String value) {
        return """
                {"name":"옷","category":"%s","measurements":{"lengthCm":65,"%s":%s}}
                """.formatted(category, key, value);
    }

    @ParameterizedTest
    @MethodSource("invalidInputs")
    void rejectsEntireRequestAndIdentifiesField(String field, String body) throws Exception {
        create(body).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value(field));
        assertNoRows();
    }

    @Test
    void rejectsMissingSessionInvalidCsrfAndInjectedOwner() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(TOP))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        mvc.perform(post(PATH).with(as(member)).contentType(MediaType.APPLICATION_JSON).content(TOP))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("INVALID_CSRF"));
        mvc.perform(post(PATH).with(as(member)).with(csrf().asHeader().useInvalidToken())
                        .contentType(MediaType.APPLICATION_JSON).content(TOP))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("INVALID_CSRF"));
        create("""
                {"name":"옷","category":"TOP","memberId":%d}
                """.formatted(other)).andExpect(status().isBadRequest());
        assertNoRows();
    }
}
