package com.ipdeon.config;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.session.web.http.CookieSerializer;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.auth.SocialLogin;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {
    private static final AuthenticationTrustResolverImpl TRUST = new AuthenticationTrustResolverImpl();
    private final JsonMapper json;

    SecurityConfig(JsonMapper json) {
        this.json = json;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectProvider<SocialLogin> socialLogin,
            ObjectProvider<CookieSerializer> cookies) throws Exception {
        socialLogin.ifAvailable(login -> login.configure(http));
        cookies.ifAvailable(serializer -> http.headers(headers -> headers
                .addHeaderWriter((request, response) -> refreshCookie(request, response, serializer))));
        var logoutRequest = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/logout");
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .anyRequest().authenticated())
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(logout -> logout
                        .logoutRequestMatcher(request -> logoutRequest.matches(request) && authenticated())
                        .logoutSuccessHandler((request, response, auth) -> response.setStatus(204)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            if (request.getServletPath().startsWith("/oauth2/authorization/")
                                    || request.getServletPath().startsWith("/login/oauth2/code/")) {
                                response.sendRedirect("/?login=failed");
                            } else {
                                authenticationRequired(response);
                            }
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            // CSRF 검사는 익명 인증 필터보다 먼저 실행된다.
                            if (!authenticated()) {
                                authenticationRequired(response);
                            } else if (exception instanceof CsrfException) {
                                writeProblem(response, HttpStatus.FORBIDDEN, "invalid-csrf", "CSRF 검증 실패",
                                        "세션과 요청의 CSRF 토큰을 확인해 주세요.", "INVALID_CSRF");
                            } else {
                                response.setStatus(HttpStatus.FORBIDDEN.value());
                            }
                        }))
                .build();
    }

    private static boolean authenticated() {
        return TRUST.isAuthenticated(SecurityContextHolder.getContext().getAuthentication());
    }

    private static void refreshCookie(HttpServletRequest request, HttpServletResponse response,
            CookieSerializer serializer) {
        if (!request.getRequestURI().startsWith("/api/v1/") || !authenticated()) {
            return;
        }
        var session = request.getSession(false);
        // 새 세션과 로그아웃은 Spring Session이 직접 처리한다.
        if (session != null && session.getId().equals(request.getRequestedSessionId())) {
            serializer.writeCookieValue(new CookieSerializer.CookieValue(request, response, session.getId()));
        }
    }

    private void authenticationRequired(HttpServletResponse response) throws IOException {
        writeProblem(response, HttpStatus.UNAUTHORIZED, "auth-required", "로그인 필요",
                "다시 로그인해 주세요.", "AUTH_REQUIRED");
    }

    private void writeProblem(HttpServletResponse response, HttpStatus status, String type,
                              String title, String detail, String code) throws IOException {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("/problems/" + type));
        problem.setTitle(title);
        problem.setProperty("code", code);
        problem.setProperty("errors", List.of());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
