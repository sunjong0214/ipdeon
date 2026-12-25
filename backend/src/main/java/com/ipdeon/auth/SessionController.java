package com.ipdeon.auth;

import java.util.Locale;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ipdeon.member.domain.Provider;

@RestController
class SessionController {
    @GetMapping("/api/v1/me")
    ResponseEntity<CurrentSession> me(OAuth2AuthenticationToken authentication, CsrfToken csrf) {
        var provider = Provider.valueOf(authentication.getAuthorizedClientRegistrationId().toUpperCase(Locale.ROOT));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CurrentSession(provider, csrf.getToken()));
    }

    record CurrentSession(Provider provider, String csrfToken) {
    }
}
