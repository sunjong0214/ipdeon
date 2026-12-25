package com.ipdeon.member.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.ipdeon.common.persistence.BaseTimeEntity;
import com.ipdeon.member.domain.Member;
import com.ipdeon.member.domain.Provider;
import com.ipdeon.member.domain.SocialIdentity;

@Entity
@Table(name = "members")
class MemberEntity extends BaseTimeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Provider provider;

    @Column(nullable = false)
    private String providerUserId;

    protected MemberEntity() {
    }

    MemberEntity(SocialIdentity identity) {
        provider = identity.provider();
        providerUserId = identity.userId();
    }

    Member toDomain() {
        return new Member(id, new SocialIdentity(provider, providerUserId));
    }
}
