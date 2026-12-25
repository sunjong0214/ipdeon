package com.ipdeon.auth;

import java.net.URI;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

final class LoginRequests implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {
    private final HttpSessionOAuth2AuthorizationRequestRepository requests =
            new HttpSessionOAuth2AuthorizationRequestRepository();

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return requests.loadAuthorizationRequest(request);
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest login, HttpServletRequest request,
            HttpServletResponse response) {
        requests.saveAuthorizationRequest(login, request, response);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request, HttpServletResponse response) {
        // Spring이 검증한 state에 더해 인증을 시작할 때 정한 제공자별 콜백 경로도 확인한다.
        var login = requests.removeAuthorizationRequest(request, response);
        if (login == null || !URI.create(login.getRedirectUri()).getPath().equals(request.getRequestURI())) {
            return null;
        }
        return login;
    }
}
