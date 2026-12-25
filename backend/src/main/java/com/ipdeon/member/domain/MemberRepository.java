package com.ipdeon.member.domain;

import java.util.Optional;

public interface MemberRepository {
    Optional<Member> find(SocialIdentity identity);

    Member create(SocialIdentity identity);
}
