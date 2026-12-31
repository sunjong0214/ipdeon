package com.ipdeon.comparison;

import java.util.UUID;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.ipdeon.MySqlTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIf("databaseAvailable")
class ComparisonIntegrationTest extends MySqlTest {
    private static final String CLOTHES = "/api/v1/clothes";
    private static final String API = "/api/v1/comparisons";
    private static final String BAND = "\"waistMinCm\":32,\"waistMaxCm\":45";
    private static final String SINGLE = "\"waistWidthCm\":38";
    private static final String LENGTH = "\"lengthCm\":100";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    long member;

    @BeforeEach void setup() {
        member = newMember();
    }

    long newMember() {
        jdbc.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES('GOOGLE',?,NOW(),NOW())",
                UUID.randomUUID().toString());
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    RequestPostProcessor as(long owner) {
        return oauth2Login().attributes(attrs -> attrs.put("memberId", owner));
    }

    long add(long owner, String category, String fields) throws Exception {
        mvc.perform(post(CLOTHES).with(as(owner)).with(csrf().asHeader()).contentType("application/json")
                .content("""
                        {"name":"옷","category":"%s","measurements":{%s}}
                        """.formatted(category, fields))).andExpect(status().isCreated());
        em.flush();
        em.clear();
        return jdbc.queryForObject("SELECT MAX(id) FROM clothes WHERE member_id=?", Long.class, owner);
    }

    long add(String fields) throws Exception { return add(member, "BOTTOM", fields); }

    ResultActions change(long id, String fields) throws Exception {
        var result = mvc.perform(patch(CLOTHES + "/" + id).with(as(member)).with(csrf().asHeader())
                .contentType("application/json").content("{\"measurements\":{" + fields + "}}"));
        em.flush();
        em.clear();
        return result;
    }

    ResultActions detail(long id) throws Exception {
        return mvc.perform(get(CLOTHES + "/" + id).with(as(member))).andExpect(status().isOk());
    }

    ResultActions request(String body) throws Exception {
        return mvc.perform(post(API).with(as(member)).with(csrf().asHeader()).contentType("application/json").content(body));
    }

    ResultActions compare(Long id, String... sizes) throws Exception {
        StringBuilder body = new StringBuilder("{\"category\":\"BOTTOM\",\"sizes\":[");
        for (int i = 0; i < sizes.length; i++) {
            if (i > 0) body.append(',');
            body.append("{\"measurements\":{").append(sizes[i]).append("}}");
        }
        body.append(']');
        if (id != null) body.append(",\"referenceClothingId\":").append(id);
        return request(body.append('}').toString());
    }

    @Test void W01_persistsAndReadsOneBand() throws Exception {
        long id = add(BAND);
        assertThat(jdbc.queryForList("SELECT measurement_condition FROM clothing_measurements WHERE clothing_id=?",
                String.class, id)).containsExactly("ELASTIC");
        detail(id).andExpect(jsonPath("$.measurements.waistMaxCm").value(45));
        mvc.perform(get(CLOTHES).with(as(member))).andExpect(jsonPath("$.items[0].measurements.waistMinCm").value(32));
    }

    @Test void W02_singleToBand() throws Exception {
        long id = add(SINGLE);
        change(id, "\"waistWidthCm\":null," + BAND).andExpect(status().isOk());
        detail(id).andExpect(jsonPath("$.measurements.waistMinCm").value(32))
                .andExpect(jsonPath("$.measurements.waistWidthCm").doesNotExist());
    }

    @Test void W03_bandToSingle() throws Exception {
        long id = add(BAND);
        change(id, "\"waistMinCm\":null,\"waistMaxCm\":null," + SINGLE).andExpect(status().isOk());
        detail(id).andExpect(jsonPath("$.measurements.waistWidthCm").value(38))
                .andExpect(jsonPath("$.measurements.length()").value(1));
    }

    @Test void W04_partialEndpointChange() throws Exception {
        long id = add(BAND);
        change(id, "\"waistMinCm\":33").andExpect(status().isOk());
        detail(id).andExpect(jsonPath("$.measurements.waistMinCm").value(33))
                .andExpect(jsonPath("$.measurements.waistMaxCm").value(45));
    }

    @Test void W05_removeRange() throws Exception {
        long id = add(BAND);
        change(id, "\"waistMinCm\":null,\"waistMaxCm\":null").andExpect(status().isOk());
        detail(id).andExpect(jsonPath("$.measurements").isEmpty());
    }

    @Test void W06_categoryReset() throws Exception {
        long id = add(BAND + "," + LENGTH);
        mvc.perform(patch(CLOTHES + "/" + id).with(as(member)).with(csrf().asHeader())
                .contentType("application/json").content("{\"category\":\"TOP\"}")).andExpect(status().isOk());
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM clothing_measurements WHERE clothing_id=?", Integer.class, id)).isZero();
    }

    @Test void W07_rejectHalfRange() throws Exception {
        long id = add(BAND);
        change(id, "\"waistMaxCm\":null").andExpect(status().isBadRequest());
        detail(id).andExpect(jsonPath("$.measurements.waistMaxCm").value(45));
    }

    @Test void P04_jointClothes() throws Exception {
        long first = add(LENGTH);
        add(LENGTH + "," + SINGLE);
        jdbc.update("UPDATE clothes SET fit_status='LIKE' WHERE id=?", first);
        compare(null, LENGTH + "," + SINGLE).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].matches.length()").value(2));
    }

    @Test void P05_jointSizes() throws Exception {
        compare(add(LENGTH), "\"lengthCm\":99", "\"lengthCm\":101")
                .andExpect(content().json("{\"recommendedIndexes\":[0,1]}"));
    }

    @Test void P06_unroundedScore() throws Exception {
        String five = SINGLE + ",\"hipWidthCm\":50,\"riseCm\":30,\"hemWidthCm\":20,\"lengthCm\":100.1";
        String six = five + ",\"thighWidthCm\":31";
        compare(add(six.replace("100.1", "100")), six, five)
                .andExpect(jsonPath("$.results[0].matches[0].meanDifferenceCm").value(0.02))
                .andExpect(jsonPath("$.results[1].matches[0].meanDifferenceCm").value(0.02))
                .andExpect(jsonPath("$.recommendedIndexes.length()").value(1))
                .andExpect(jsonPath("$.recommendedIndexes[0]").value(0));
    }

    @Test void P07_rangeOnlyAndPriority() throws Exception {
        long id = add(SINGLE + "," + LENGTH);
        compare(id, BAND).andExpect(jsonPath("$.results[0].status").value("RANGE_ONLY"))
                .andExpect(jsonPath("$.results[0].rangeNotices[0].waistRange.status").value("INCLUDED"))
                .andExpect(jsonPath("$.results[0].matches").isEmpty())
                .andExpect(jsonPath("$.recommendedIndexes").isEmpty());
        compare(id, BAND + ",\"lengthCm\":104", "\"waistMinCm\":40,\"waistMaxCm\":45," + LENGTH)
                .andExpect(jsonPath("$.results[1].matches[0].waistRange.gapCm").value(2))
                .andExpect(jsonPath("$.recommendedIndexes.length()").value(1))
                .andExpect(jsonPath("$.recommendedIndexes[0]").value(0));
    }

    @Test void A01_sessionRequired() throws Exception {
        mvc.perform(post(API).with(csrf().asHeader())).andExpect(status().isUnauthorized());
    }

    @Test void A02_csrfRequired() throws Exception {
        mvc.perform(post(API).with(as(member))).andExpect(status().isForbidden());
    }

    @Test void A03_privateReference() throws Exception {
        compare(add(newMember(), "BOTTOM", BAND), SINGLE).andExpect(status().isNotFound());
        long id = add(BAND);
        jdbc.update("UPDATE clothes SET deleted_at=NOW() WHERE id=?", id);
        compare(id, SINGLE).andExpect(status().isNotFound());
    }

    @Test void A04_wrongCategory() throws Exception {
        compare(add(member, "TOP", LENGTH), LENGTH).andExpect(status().isBadRequest());
    }

    @Test void A05_invalidBody() throws Exception {
        compare(null).andExpect(status().isBadRequest());
        request("{\"category\":\"TOP\",\"sizes\":[{}],\"savedProductId\":1}").andExpect(status().isBadRequest());
        compare(null, "\"waistMinCm\":40").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("sizes[0].measurements.waistMaxCm"));
        compare(null, "\"lengthCm\":\"100\"").andExpect(status().isBadRequest());
        request("{\"category\":\"TOP\",\"sizes\":[null]}").andExpect(status().isBadRequest());
    }

    @Test void A06_emptyWardrobe() throws Exception {
        compare(null, "", LENGTH).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("NO_INPUT"))
                .andExpect(jsonPath("$.results[1].status").value("NO_CLOTHES"));
    }

    @Test void A07_partialComparison() throws Exception {
        compare(add(SINGLE), LENGTH, SINGLE).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("NO_COMMON_MEASUREMENTS"))
                .andExpect(jsonPath("$.results[1].sizeIndex").value(1))
                .andExpect(jsonPath("$.recommendedIndexes[0]").value(1));
    }

    @Test void A08_onlyActiveOwnCategory() throws Exception {
        add(newMember(), "BOTTOM", LENGTH);
        add(member, "TOP", LENGTH);
        jdbc.update("UPDATE clothes SET deleted_at=NOW() WHERE id=?", add(LENGTH));
        long active = add("\"lengthCm\":101");
        compare(null, LENGTH).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.mode").value("AUTO"))
                .andExpect(jsonPath("$.results[0].matches[0].clothing.id").value(active))
                .andExpect(jsonPath("$.recommendedIndexes").isEmpty());
    }
}
