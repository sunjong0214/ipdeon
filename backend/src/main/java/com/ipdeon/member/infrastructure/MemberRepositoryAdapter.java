package com.ipdeon.member.infrastructure;

import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import com.ipdeon.member.domain.DuplicateSocialIdentityException;
import com.ipdeon.member.domain.Member;
import com.ipdeon.member.domain.MemberRepository;
import com.ipdeon.member.domain.SocialIdentity;

@Repository
class MemberRepositoryAdapter implements MemberRepository {
    private final MemberJpaRepository repository;

    MemberRepositoryAdapter(MemberJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Member> find(SocialIdentity identity) {
        return repository.findByProviderAndProviderUserId(identity.provider(), identity.userId())
                .map(MemberEntity::toDomain);
    }

    @Override
    public Member create(SocialIdentity identity) {
        try {
            // Spring Data의 저장 트랜잭션 안에서 유일 키 충돌을 확인한다.
            return repository.saveAndFlush(new MemberEntity(identity)).toDomain();
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && violation.getErrorCode() == 1062
                    && ("uq_members_provider_user".equals(violation.getConstraintName())
                        || "members.uq_members_provider_user".equals(violation.getConstraintName()))) {
                throw new DuplicateSocialIdentityException(exception);
            }
            throw exception;
        }
    }
}
