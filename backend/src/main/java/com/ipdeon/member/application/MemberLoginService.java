package com.ipdeon.member.application;

import org.springframework.stereotype.Service;

import com.ipdeon.member.domain.DuplicateSocialIdentityException;
import com.ipdeon.member.domain.Member;
import com.ipdeon.member.domain.MemberRepository;
import com.ipdeon.member.domain.SocialIdentity;

@Service
public class MemberLoginService {
    private final MemberRepository members;

    public MemberLoginService(MemberRepository members) {
        this.members = members;
    }

    public record LoginResult(Member member, boolean created) {}

    public LoginResult login(SocialIdentity identity) {
        var existing = members.find(identity);
        if (existing.isPresent()) return new LoginResult(existing.get(), false);
        try {
            return new LoginResult(members.create(identity), true);
        } catch (DuplicateSocialIdentityException conflict) {
            // 다른 요청이 회원을 만들었으므로 이 요청은 기존 회원 로그인이다.
            return new LoginResult(members.find(identity).orElseThrow(() -> conflict), false);
        }
    }
}
