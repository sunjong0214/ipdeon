package com.ipdeon.config;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ipdeon.comparison.application.ComparisonService;
import com.ipdeon.member.application.MemberWithdrawalService;
import com.ipdeon.savedproduct.application.ProductQueryService;
import com.ipdeon.savedproduct.application.ProductService;
import com.ipdeon.savedproduct.application.ProductDeleteService;
import com.ipdeon.savedproduct.application.ProductUpdateService;
import com.ipdeon.sizechart.application.SizeChartRecognitionService;
import com.ipdeon.sizechart.application.ChartReader;
import com.ipdeon.sizechart.application.DailyQuota;
import com.ipdeon.wardrobe.application.ClothingCreateService;
import com.ipdeon.wardrobe.application.ClothingDeleteService;
import com.ipdeon.wardrobe.application.ClothingImageQueryService;
import com.ipdeon.wardrobe.application.ClothingQueryService;
import com.ipdeon.wardrobe.application.ClothingUpdateService;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest
@Import(SecurityConfig.class)
class SecurityConfigTest {
    @Autowired
    MockMvc mvc;

    @MockitoBean
    MemberWithdrawalService withdrawal;

    @MockitoBean
    ComparisonService comparisons;

    @MockitoBean
    ProductService products;

    @MockitoBean
    ProductUpdateService productUpdates;

    @MockitoBean
    ProductDeleteService productDeletes;

    @MockitoBean
    ProductQueryService productQueries;

    @MockitoBean
    SizeChartRecognitionService recognitions;

    @MockitoBean
    ClothingQueryService clothes;

    @MockitoBean
    ClothingImageQueryService images;

    @MockitoBean
    ClothingCreateService registration;

    @MockitoBean
    ClothingUpdateService updates;

    @MockitoBean
    ClothingDeleteService deletions;

    @Test
    void wardrobeFailureDoesNotExposeInternalDetails() throws Exception {
        var roles = List.of(new SimpleGrantedAuthority("ROLE_USER"));
        var user = new DefaultOAuth2User(roles, Map.of("memberId", 42L), "memberId");
        var kakao = new OAuth2AuthenticationToken(user, roles, "kakao");
        when(clothes.list(42L, null)).thenThrow(new IllegalStateException("internal-db-detail"));
        mvc.perform(get("/api/v1/clothes").with(authentication(kakao)))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.errors").isEmpty())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("internal-db-detail"))));
    }

    @Test
    void anonymousReadRequiresLoginWithoutCreatingASession() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.type").value("/problems/auth-required"))
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void anonymousWriteRequiresLoginEvenWithoutCsrfToken() throws Exception {
        mvc.perform(post("/api/v1/comparisons"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
    }

    @Test
    @WithMockUser
    void authenticatedWriteRequiresCsrfToken() throws Exception {
        mvc.perform(post("/api/v1/comparisons"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_CSRF"));
    }

    @Test
    void sessionExposesOnlyProviderAndCsrfToken() throws Exception {
        var roles = List.of(new SimpleGrantedAuthority("ROLE_USER"));
        var user = new DefaultOAuth2User(roles, Map.of("memberId", 42L), "memberId");
        var kakao = new OAuth2AuthenticationToken(user, roles, "kakao");
        mvc.perform(get("/api/v1/me").with(authentication(kakao)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.provider").value("KAKAO"))
                .andExpect(jsonPath("$.csrfToken").isNotEmpty())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @WithMockUser
    void logoutRequiresCsrfAndSucceedsWithoutABody() throws Exception {
        mvc.perform(post("/api/v1/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_CSRF"));
        mvc.perform(post("/api/v1/logout").with(csrf().asHeader()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    private static final String RECOGNIZE = "/api/v1/size-charts/recognitions";

    @Test void S01() throws Exception {
        mvc.perform(multipart(RECOGNIZE).with(csrf().asHeader())).andExpect(status().isUnauthorized());
    }

    @Test void S02() throws Exception {
        mvc.perform(multipart(RECOGNIZE).with(oauth2Login())).andExpect(status().isForbidden());
    }

    @Test void I03() throws Exception {
        mvc.perform(multipart(RECOGNIZE).file("image", new byte[5242881]).param("category", "TOP")
                .with(oauth2Login()).with(csrf().asHeader())).andExpect(status().is(413));
        verifyNoInteractions(recognitions);
    }

    @Test void I05AndI06() throws Exception {
        for (int count : List.of(0, 1, 2)) {
            var request = multipart(RECOGNIZE).param("category", "TOP");
            for (int i = 0; i < count; i++) request.file("image", new byte[count - 1]);
            mvc.perform(request.with(oauth2Login()).with(csrf().asHeader())).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(recognitions);
    }

    @Test void recognitionErrors() throws Exception {
        when(recognitions.recognize(eq(42L), any(), any(), any()))
                .thenThrow(new DailyQuota.Exceeded(), new ChartReader.TimedOut(), new ChartReader.Unavailable(),
                        new com.ipdeon.sizechart.domain.Chart.InvalidChart());
        for (int status : List.of(429, 504, 503, 502)) {
            mvc.perform(multipart(RECOGNIZE).file("image", new byte[1]).param("category", "BOTTOM")
                    .with(oauth2Login().attributes(a -> a.put("memberId", 42L))).with(csrf().asHeader()))
                    .andExpect(status().is(status)).andExpect(jsonPath("$.code").isNotEmpty());
        }
    }
}
