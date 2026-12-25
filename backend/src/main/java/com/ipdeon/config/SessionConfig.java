package com.ipdeon.config;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.web.http.DefaultCookieSerializer;

@Configuration(proxyBeanMethods = false)
class SessionConfig {
    @Bean
    DefaultCookieSerializer cookieSerializer(ServerProperties server) {
        var settings = server.getServlet().getSession().getCookie();
        var serializer = new DefaultCookieSerializer() {
            @Override
            public List<String> readCookieValues(HttpServletRequest request) {
                // 상태 확인과 공개 문서 조회로 JDBC 세션의 마지막 활동 시각이 바뀌지 않게 한다.
                String path = request.getServletPath();
                if (path.startsWith("/api/") || path.startsWith("/oauth2/authorization/")
                        || path.startsWith("/login/oauth2/code/")) {
                    return super.readCookieValues(request);
                }
                return List.of();
            }
        };
        serializer.setCookieName(settings.getName());
        serializer.setCookieMaxAge(Math.toIntExact(settings.getMaxAge().toSeconds()));
        serializer.setUseHttpOnlyCookie(settings.getHttpOnly());
        serializer.setSameSite(settings.getSameSite().attributeValue());
        if (settings.getSecure() != null) {
            serializer.setUseSecureCookie(settings.getSecure());
        }
        return serializer;
    }
}
