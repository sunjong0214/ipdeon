package com.ipdeon.member.domain;

import java.util.Objects;

public record SocialIdentity(Provider provider, String userId) {
    public SocialIdentity {
        Objects.requireNonNull(provider);
        if (userId == null || userId.isBlank() || userId.length() > 255) {
            throw new IllegalArgumentException("소셜 사용자 ID가 올바르지 않습니다.");
        }
    }
}
