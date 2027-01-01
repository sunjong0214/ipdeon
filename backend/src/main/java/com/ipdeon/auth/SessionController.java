package com.ipdeon.auth;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ipdeon.member.application.MemberWithdrawalService;
import com.ipdeon.member.domain.Provider;

@RestController
public class SessionController {
    private final MemberWithdrawalService withdrawal;

    SessionController(MemberWithdrawalService withdrawal) {
        this.withdrawal = withdrawal;
    }

    @DeleteMapping("/api/v1/me")
    ResponseEntity<?> withdraw(OAuth2AuthenticationToken authentication, HttpServletRequest request) {
        var result = withdrawal.withdraw(authentication.getPrincipal().getAttribute("memberId"));
        clearSession(request);
        if (result == MemberWithdrawalService.Result.MISSING) {
            var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요.");
            problem.setTitle("로그인 필요");
            problem.setType(URI.create("/problems/auth-required"));
            problem.setProperty("code", "AUTH_REQUIRED");
            problem.setProperty("errors", List.of());
            return ResponseEntity.status(401).cacheControl(CacheControl.noStore()).body(problem);
        }
        if (result == MemberWithdrawalService.Result.CLEANUP_PENDING) {
            throw new IllegalStateException("Withdrawal cleanup pending");
        }
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    static void clearSession(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    @GetMapping("/api/v1/me")
    ResponseEntity<CurrentSession> me(OAuth2AuthenticationToken authentication, CsrfToken csrf) {
        var provider = Provider.valueOf(authentication.getAuthorizedClientRegistrationId().toUpperCase(Locale.ROOT));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CurrentSession(provider, csrf.getToken()));
    }

    record CurrentSession(Provider provider, String csrfToken) {
    }
}
