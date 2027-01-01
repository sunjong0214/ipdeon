package com.ipdeon.auth;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Stream;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// 단일 서버에서 같은 회원의 일반 요청은 병행하고 탈퇴만 배타적으로 처리한다.
@Component
@Profile("oauth")
class MemberAccess {
    private final ReentrantReadWriteLock[] gates = Stream.generate(() -> new ReentrantReadWriteLock(true))
            .limit(256).toArray(ReentrantReadWriteLock[]::new);
    private final JdbcTemplate db;

    MemberAccess(JdbcTemplate db) {
        this.db = db;
    }

    Lock gate(long member, boolean withdrawal) {
        var gate = gates[Math.floorMod(member, gates.length)];
        return withdrawal ? gate.writeLock() : gate.readLock();
    }

    boolean exists(long member) {
        return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM members WHERE id=?)", Boolean.class, member));
    }
}
