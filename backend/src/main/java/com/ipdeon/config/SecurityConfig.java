package com.ipdeon.config;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {
    private final JsonMapper json;

    SecurityConfig(JsonMapper json) {
        this.json = json;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .anyRequest().authenticated())
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> authenticationRequired(response))
                        .accessDeniedHandler((request, response, exception) -> {
                            // CSRF 검사는 익명 인증 필터보다 먼저 실행된다.
                            if (SecurityContextHolder.getContext().getAuthentication() == null) {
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
