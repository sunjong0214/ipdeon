package com.ipdeon.wardrobe;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.MySqlTest;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIf("databaseAvailable")
class ClothingListIntegrationTest extends MySqlTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private long a, b, c;
    private long grey, black, jeans, shirt;

    @BeforeEach
    void wardrobe() {
        a = member();
        b = member();
        c = member();
        grey = insert(a, "회색 출근 니트", "TOP", 20);
        black = insert(a, "검은 루즈핏 니트", "TOP", 22);
        jeans = insert(a, "진청 데님", "BOTTOM", 22);
        long deleted = insert(a, "삭제한 맨투맨", "TOP", 23);
        shirt = insert(b, "흰색 셔츠", "TOP", 24);
        jdbc.update("UPDATE clothes SET deleted_at = NOW() WHERE id = ?", deleted);
        jdbc.update("UPDATE clothes SET size_label = 'M', fit_status = 'LIKE' WHERE id = ?", grey);
        jdbc.update("UPDATE clothes SET image_key = 'private-key' WHERE id = ?", black);
        jdbc.update("""
                INSERT INTO clothing_measurements(clothing_id, part, method, value_cm)
                VALUES (?, 'CHEST', 'FLAT', 54.5), (?, 'WAIST', 'FLAT', 39), (?, 'SHOULDER', 'WIDTH', 40)
                """, grey, jeans, jeans);
    }

    @Test
    void listQueryCountIsIndependentOfClothingCount(@Autowired jakarta.persistence.EntityManagerFactory factory)
            throws Exception {
        var stats = factory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean original = stats.isStatisticsEnabled();
        stats.setStatisticsEnabled(true);
        try {
            long before = stats.getPrepareStatementCount();
            list(a, "").andExpect(status().isOk());
            org.assertj.core.api.Assertions.assertThat(stats.getPrepareStatementCount() - before).isEqualTo(2);
            before = stats.getPrepareStatementCount();
            list(c, "").andExpect(status().isOk());
            org.assertj.core.api.Assertions.assertThat(stats.getPrepareStatementCount() - before).isEqualTo(1);
        } finally {
            stats.setStatisticsEnabled(original);
        }
    }

    private long member() {
        jdbc.update("""
                INSERT INTO members (provider, provider_user_id, created_at, updated_at)
                VALUES ('GOOGLE', ?, NOW(), NOW())
                """, UUID.randomUUID().toString());
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private long insert(long member, String name, String category, int day) {
        jdbc.update("""
                INSERT INTO clothes (member_id, name, category, created_at, updated_at)
                VALUES (?, ?, ?, '2026-12-19 10:00:00', ?)
                """, member, name, category, "2026-12-" + day + " 10:00:00");
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private ResultActions list(long member, String query) throws Exception {
        return mvc.perform(get("/api/v1/clothes" + query)
                .with(oauth2Login().attributes(attributes -> attributes.put("memberId", member))));
    }

    @Test
    void listsOnlyActiveClothesOfCurrentMemberInStableOrder() throws Exception {
        list(a, "").andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].id").value(jeans))
                .andExpect(jsonPath("$.items[1].id").value(black))
                .andExpect(jsonPath("$.items[2].id").value(grey));
        list(b, "").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(shirt));
        list(c, "").andExpect(status().isOk()).andExpect(content().json("{\"items\":[]}"));
        list(a, "?memberId=" + b).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[?(@.name == '흰색 셔츠')]").isEmpty());

        jdbc.update("UPDATE clothes SET updated_at = '2026-12-25 10:00:00' WHERE id = ?", grey);
        list(a, "").andExpect(jsonPath("$.items[0].id").value(grey))
                .andExpect(jsonPath("$.items[1].id").value(jeans))
                .andExpect(jsonPath("$.items[2].id").value(black));
    }

    @Test
    void filtersBeforeReturningOnlyTheSummaryFieldsAndEnteredMeasurements() throws Exception {
        list(a, "?category=TOP").andExpect(status().isOk())
                .andExpect(content().json("""
                        {"items":[
                          {"id":%d,"name":"검은 루즈핏 니트","category":"TOP","sizeLabel":null,
                           "fitStatus":"UNRATED","imageUrl":"/api/v1/clothes/%d/image","measurements":{}},
                          {"id":%d,"name":"회색 출근 니트","category":"TOP","sizeLabel":"M",
                           "fitStatus":"LIKE","imageUrl":null,"measurements":{"chestWidthCm":54.5}}
                        ]}
                        """.formatted(black, black, grey), org.springframework.test.json.JsonCompareMode.STRICT));
        list(a, "?category=BOTTOM").andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(jeans))
                .andExpect(jsonPath("$.items[0].measurements.length()").value(1))
                .andExpect(jsonPath("$.items[0].measurements.waistWidthCm").value(39.0));
        list(b, "?category=BOTTOM").andExpect(status().isOk()).andExpect(content().json("{\"items\":[]}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OUTER", "top", "", "TOP&category=BOTTOM", "TOP&category=TOP"})
    void rejectsInvalidOrRepeatedCategories(String category) throws Exception {
        list(a, "?category=" + category).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value("category"));
    }
}
