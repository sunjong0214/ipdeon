package com.ipdeon.auth;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Component;

import com.ipdeon.member.application.MemberLoginService;
import com.ipdeon.member.domain.Provider;
import com.ipdeon.member.domain.SocialIdentity;

@Component
@Profile("oauth")
public class SocialLogin {
    private static final Logger log = LoggerFactory.getLogger(SocialLogin.class);
    private final MemberLoginService members;
    private final MemberAccess access;

    public SocialLogin(MemberLoginService members, MemberAccess access) {
        this.access = access;
        this.members = members;
    }

    public void configure(HttpSecurity http) {
        http.addFilterBefore((req, res, chain) -> {
            var request = (HttpServletRequest) req;
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (!(auth instanceof OAuth2AuthenticationToken user) || !request.getServletPath().startsWith("/api/v1/")) {
                chain.doFilter(req, res);
                return;
            }
            long id = user.getPrincipal().getAttribute("memberId");
            boolean withdrawing = "DELETE".equals(request.getMethod()) && "/api/v1/me".equals(request.getServletPath());
            var lock = access.gate(id, withdrawing);
            lock.lock();
            try {
                // 대기하는 동안 다른 기기에서 탈퇴가 완료됐을 수 있다.
                if (!access.exists(id)) SessionController.clearSession(request);
                chain.doFilter(req, res);
            } finally {
                lock.unlock();
            }
        }, AuthorizationFilter.class);
        var kakao = new DefaultOAuth2UserService();
        var google = new OidcUserService();
        google.setRetrieveUserInfo(request -> false); // 검증된 ID 토큰의 sub만 사용한다.
        http.oauth2Login(login -> login
                .loginPage("/")
                .authorizationEndpoint(endpoint -> endpoint.authorizationRequestRepository(new LoginRequests()))
                .authorizedClientService(new LoginOnlyClients())
                .userInfoEndpoint(info -> info
                        .userService(request -> {
                            try {
                                return kakao.loadUser(request);
                            } catch (IllegalArgumentException ex) {
                                throw new OAuth2AuthenticationException(new OAuth2Error("invalid_user_info_response"), ex);
                            }
                        })
                        .oidcUserService(google))
                .withObjectPostProcessor(new ObjectPostProcessor<OAuth2LoginAuthenticationFilter>() {
                    @Override
                    public <O extends OAuth2LoginAuthenticationFilter> O postProcess(O filter) {
                        // 세션을 발급하기 전에 입던 회원과 연결하고 제공자 응답은 버린다.
                        filter.setAuthenticationResultConverter(SocialLogin.this::authenticate);
                        return filter;
                    }
                })
                .successHandler(this::success)
                .failureHandler(this::failure));
    }

    private OAuth2AuthenticationToken authenticate(OAuth2LoginAuthenticationToken login) {
        String registration = login.getClientRegistration().getRegistrationId();
        try {
            var principal = login.getPrincipal();
            SocialIdentity identity = switch (registration) {
                case "kakao" -> {
                    Object id = principal.getAttribute("id");
                    if (!(id instanceof Long || id instanceof Integer)) {
                        throw new IllegalArgumentException("카카오 회원번호가 없습니다.");
                    }
                    yield new SocialIdentity(Provider.KAKAO, id.toString());
                }
                case "google" -> new SocialIdentity(Provider.GOOGLE, ((OidcUser) principal).getIdToken().getSubject());
                default -> throw new IllegalArgumentException("지원하지 않는 제공자입니다.");
            };
            var result = members.login(identity);
            var roles = List.of(new SimpleGrantedAuthority("ROLE_USER"));
            var user = new DefaultOAuth2User(roles,
                    Map.of("memberId", result.member().id(), "created", result.created()), "memberId");
            return new OAuth2AuthenticationToken(user, roles, registration);
        } catch (IllegalArgumentException ex) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_identity"), ex);
        } catch (RuntimeException ex) {
            throw new OAuth2AuthenticationException(new OAuth2Error("member_login_failed"), ex);
        }
    }

    private void success(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        // 첫 /me 요청들이 같은 세션에 CSRF 토큰을 동시에 삽입하지 않도록 리다이렉트 전에 생성한다.
        var user = ((OAuth2AuthenticationToken) authentication).getPrincipal();
        long id = user.getAttribute("memberId");
        var lock = access.gate(id, false);
        lock.lock();
        try {
            if (!access.exists(id)) {
                SessionController.clearSession(request);
                response.sendRedirect("/?login=failed");
                return;
            }
            var csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
            csrf.getToken();
            response.sendRedirect(Boolean.TRUE.equals(user.getAttribute("created")) ? "/?login=created" : "/");
        } finally {
            lock.unlock();
        }
    }

    private void failure(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        String provider = switch (request.getServletPath()) {
            case "/login/oauth2/code/kakao" -> "kakao";
            case "/login/oauth2/code/google" -> "google";
            default -> "unknown";
        };
        var error = ex instanceof OAuth2AuthenticationException oauth ? oauth.getError() : new OAuth2Error("unknown");
        if (provider.equals("kakao") && "access_denied".equals(error.getErrorCode())
                && "User denied access".equals(error.getDescription())) {
            response.sendRedirect("/");
            return;
        }
        // 외부에서 전달한 오류 설명, 인가 코드, 토큰, URL은 로그나 응답에 담지 않는다.
        String code = error.getErrorCode();
        String stage = switch (code) {
            case "member_login_failed" -> "member";
            case "invalid_user_info_response", "invalid_identity", "invalid_id_token", "invalid_nonce" -> "identity";
            case "invalid_token_response", "invalid_grant", "invalid_client" -> "token";
            case "authorization_request_not_found", "invalid_request", "access_denied", "invalid_state_parameter",
                    "server_error", "temporarily_unavailable" -> "authorization";
            default -> "unknown";
        };
        log.warn("소셜 로그인 실패 provider={} stage={} code={}", provider, stage,
                stage.equals("unknown") ? "unknown" : code);
        response.sendRedirect("/?login=failed");
    }

    // 외부 API를 다시 호출하지 않으므로 액세스·갱신 토큰을 저장하지 않는다.
    private static final class LoginOnlyClients implements OAuth2AuthorizedClientService {
        @Override
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String registration, String principal) {
            return null;
        }

        @Override
        public void saveAuthorizedClient(OAuth2AuthorizedClient client, Authentication principal) {
        }

        @Override
        public void removeAuthorizedClient(String registration, String principal) {
        }
    }
}
