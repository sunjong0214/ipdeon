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

    public Member login(SocialIdentity identity) {
        return members.find(identity).orElseGet(() -> {
            try {
                return members.create(identity);
            } catch (DuplicateSocialIdentityException conflict) {
                // 삽입 트랜잭션이 롤백된 뒤 다른 요청이 커밋한 회원을 읽는다.
                return members.find(identity).orElseThrow(() -> conflict);
            }
        });
    }
}
