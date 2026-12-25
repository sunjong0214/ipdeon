package com.ipdeon.member.infrastructure;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ipdeon.member.domain.Provider;

interface MemberJpaRepository extends JpaRepository<MemberEntity, Long> {
    Optional<MemberEntity> findByProviderAndProviderUserId(Provider provider, String providerUserId);
}
