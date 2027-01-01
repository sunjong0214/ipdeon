package com.ipdeon.image.application;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.ipdeon.image.infrastructure.PendingImageDeletionRepository;

@Service
public class ImageOperations {
    private static final Logger log = LoggerFactory.getLogger(ImageOperations.class);
    private final JdbcTemplate db;
    private final ImageStorage storage;
    private final PendingImageDeletionRepository pending;
    private final TransactionTemplate separate;
    // 단일 서버에서 재시도 작업이 진행 중인 파일을 건드리지 않게 한다.
    private final Set<String> active = ConcurrentHashMap.newKeySet();

    public ImageOperations(JdbcTemplate db, ImageStorage storage, PendingImageDeletionRepository pending,
                           PlatformTransactionManager transactions) {
        this.db = db;
        this.storage = storage;
        this.pending = pending;
        separate = new TransactionTemplate(transactions);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private void reserve(long member, Collection<String> keys, String action) {
        var acquired = new ArrayList<String>();
        try {
            for (String key : keys) {
                if (!active.add(key)) throw new IllegalStateException("Image operation in progress");
                acquired.add(key);
            }
            // 파일에 손대기 전에 기록을 독립 커밋한다. 외부 트랜잭션이 롤백되면 이 상태가 남는다.
            separate.executeWithoutResult(tx -> db.batchUpdate("""
                    INSERT INTO image_operations (image_key, member_id, action) VALUES (?, ?, ?)
                    """, keys, 100, (statement, key) -> {
                statement.setString(1, key);
                statement.setLong(2, member);
                statement.setString(3, action);
            }));
        } catch (RuntimeException failure) {
            acquired.forEach(active::remove);
            throw failure;
        }
    }

    void startUpload(long member, String key) {
        reserve(member, List.of(key), "UPLOAD");
    }

    void linked(String key) {
        // 옷·상품 연결과 같은 트랜잭션이므로 커밋된 사진은 복구 대상이 아니다.
        if (db.update("DELETE FROM image_operations WHERE image_key=? AND action='UPLOAD'", key) != 1) {
            throw new IllegalStateException("Missing upload record");
        }
    }

    void finishUpload(String key, boolean forget) {
        try {
            if (forget) separate.executeWithoutResult(tx -> linked(key));
        } catch (RuntimeException failure) {
            log.warn("업로드 기록 정리 실패 cause={}", failure.getClass().getSimpleName());
        } finally {
            active.remove(key);
        }
    }

    public void quarantine(long member, List<String> keys, List<String> reserved) {
        if (keys.isEmpty()) return;
        reserve(member, keys, "RESTORE");
        reserved.addAll(keys);
        try {
            // 회원 삭제와 함께 커밋될 때만 PURGE로 전환한다.
            int count = db.update("""
                    UPDATE image_operations SET action='PURGE', member_id=NULL
                    WHERE member_id=? AND action='RESTORE'
                    """, member);
            if (count != keys.size()) throw new IllegalStateException("Unresolved withdrawal images");
            for (String key : keys) storage.quarantine(key);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public boolean finishWithdrawal(List<String> keys) {
        boolean complete = true;
        for (String key : keys) {
            try {
                if (!recover(key)) complete = false;
            } finally {
                active.remove(key);
            }
        }
        return complete;
    }

    public boolean recoverOwner(long member) {
        return retry(db.queryForList("SELECT image_key FROM image_operations WHERE member_id=?", String.class, member));
    }

    public void recoverAll() {
        retry(db.queryForList("SELECT image_key FROM image_operations", String.class));
    }

    private boolean retry(List<String> keys) {
        boolean complete = true;
        for (String key : keys) {
            if (!active.add(key)) {
                complete = false;
                continue;
            }
            try {
                if (!recover(key)) complete = false;
            } finally {
                active.remove(key);
            }
        }
        return complete;
    }

    private boolean recover(String key) {
        try {
            separate.executeWithoutResult(tx -> {
                var rows = db.queryForList("SELECT action FROM image_operations WHERE image_key=? FOR UPDATE",
                        String.class, key);
                if (rows.isEmpty()) return;
                try {
                    switch (rows.getFirst()) {
                        case "UPLOAD" -> {
                            if (pending.referenceExists(key) == 0) storage.delete(key);
                        }
                        case "RESTORE" -> storage.restore(key);
                        case "PURGE" -> storage.purge(key);
                        default -> throw new IllegalStateException("Unknown image action");
                    }
                } catch (IOException ex) {
                    throw new UncheckedIOException(ex);
                }
                db.update("DELETE FROM image_operations WHERE image_key=?", key);
            });
            return true;
        } catch (RuntimeException failure) {
            log.warn("사진 작업 재시도 필요 cause={}", failure.getClass().getSimpleName());
            return false;
        }
    }

    @Component
    @ConditionalOnProperty(name = "ipdeon.images.scheduling", matchIfMissing = true)
    static class Recovery implements ApplicationRunner {
        private final ImageOperations images;
        Recovery(ImageOperations images) { this.images = images; }

        @Override public void run(org.springframework.boot.ApplicationArguments args) { images.recoverAll(); }

        @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
        public void retry() { images.recoverAll(); }
    }
}
