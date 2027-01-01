package com.ipdeon.member.infrastructure;

import java.util.LinkedHashSet;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WithdrawalRepository {
    private final JdbcTemplate db;

    public WithdrawalRepository(JdbcTemplate db) {
        this.db = db;
    }

    public boolean lockMember(long member) {
        return !db.queryForList("SELECT id FROM members WHERE id=? FOR UPDATE", Long.class, member).isEmpty();
    }

    public List<String> imageKeys(long member) {
        var keys = new LinkedHashSet<String>();
        for (String table : List.of("clothes", "saved_products", "pending_image_deletions")) {
            keys.addAll(db.queryForList("SELECT image_key FROM " + table + " WHERE member_id=? FOR UPDATE",
                    String.class, member));
        }
        keys.remove(null);
        if (!keys.isEmpty()) {
            // 과거 데이터에 공유 키가 있으면 타인의 파일을 격리하지 않는다.
            for (String key : keys) {
                Integer shared = db.queryForObject("""
                        SELECT EXISTS(SELECT 1 FROM clothes WHERE image_key=? AND member_id<>?)
                            OR EXISTS(SELECT 1 FROM saved_products WHERE image_key=? AND member_id<>?)
                            OR EXISTS(SELECT 1 FROM pending_image_deletions WHERE image_key=? AND member_id<>?)
                            OR EXISTS(SELECT 1 FROM image_operations WHERE image_key=?)
                        """, Integer.class, key, member, key, member, key, member, key);
                if (shared != 0) throw new IllegalStateException("Conflicting image ownership");
            }
        }
        return List.copyOf(keys);
    }

    public void remove(long member) {
        db.update("""
                DELETE m FROM product_size_measurements m
                JOIN product_sizes s ON s.id=m.product_size_id
                JOIN saved_products p ON p.id=s.saved_product_id WHERE p.member_id=?
                """, member);
        db.update("""
                DELETE s FROM product_sizes s JOIN saved_products p ON p.id=s.saved_product_id
                WHERE p.member_id=?
                """, member);
        db.update("DELETE FROM saved_products WHERE member_id=?", member);
        db.update("""
                DELETE m FROM clothing_measurements m JOIN clothes c ON c.id=m.clothing_id WHERE c.member_id=?
                """, member);
        db.update("DELETE FROM clothes WHERE member_id=?", member);
        db.update("DELETE FROM pending_image_deletions WHERE member_id=?", member);
        // Spring Session JDBC의 principal은 소셜 제공자 ID가 아니라 입던 회원 ID다.
        db.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?", Long.toString(member));
        if (db.update("DELETE FROM members WHERE id=?", member) != 1) throw new IllegalStateException("Member missing");
    }
}
