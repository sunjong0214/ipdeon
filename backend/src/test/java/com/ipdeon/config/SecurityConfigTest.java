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
import org.springframework.test.web.servlet.MockMvc;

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
}
