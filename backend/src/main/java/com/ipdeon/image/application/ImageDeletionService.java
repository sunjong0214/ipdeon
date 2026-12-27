package com.ipdeon.image.application;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ipdeon.image.infrastructure.PendingImageDeletionEntity;
import com.ipdeon.image.infrastructure.PendingImageDeletionRepository;

@Service
public class ImageDeletionService {
    private static final Logger log = LoggerFactory.getLogger(ImageDeletionService.class);
    private final PendingImageDeletionRepository pending;
    private final ImageStorage storage;
    private final TransactionTemplate separate;

    public ImageDeletionService(PendingImageDeletionRepository pending, ImageStorage storage,
                                PlatformTransactionManager transactions) {
        this.pending = pending;
        this.storage = storage;
        this.separate = new TransactionTemplate(transactions);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void detach(long memberId, String oldKey) {
        if (oldKey == null) return;
        long taskId = pending.save(new PendingImageDeletionEntity(memberId, oldKey, LocalDateTime.now())).id();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                attempt(taskId);
            }
        });
    }

    public void attempt(long id) {
        try {
            // 즉시 처리와 스케줄러가 겹치면 잠금 후 삭제 여부와 다음 실행 시각을 재확인한다.
            separate.executeWithoutResult(tx -> pending.findLockedById(id).ifPresent(task -> {
                if (!task.due(LocalDateTime.now())) return;
                if (pending.referenceExists(task.imageKey()) != 0) {
                    int count = task.failed(LocalDateTime.now());
                    log.warn("사진 삭제 보류 task={} count={} cause=ReferencedKey", id, count);
                    return;
                }
                try {
                    storage.delete(task.imageKey());
                } catch (IOException | RuntimeException ex) {
                    int count = task.failed(LocalDateTime.now());
                    var level = count >= 5 || ex instanceof AccessDeniedException ? log.atWarn() : log.atInfo();
                    level.log("사진 삭제 재시도 task={} count={} cause={}", id, count, ex.getClass().getSimpleName());
                    return;
                }
                pending.delete(task);
            }));
        } catch (RuntimeException ex) {
            // 이미 커밋된 옷 변경의 응답을 유지한다. 대기 행은 다음 조회에서 다시 처리한다.
            log.warn("사진 삭제 작업 처리 실패 task={} cause={}", id, ex.getClass().getSimpleName());
        }
    }

    void checkUncertainUpload(String key) {
        try {
            var linked = separate.execute(tx -> pending.referenceExists(key));
            if (Integer.valueOf(0).equals(linked)) log.error("사진 커밋 결과 불명확. 미연결 파일 점검 필요");
        } catch (RuntimeException ex) {
            log.error("사진 연결 확인 실패. 수동 점검 필요 cause={}", ex.getClass().getSimpleName());
        }
    }

    void cleanRollback(long memberId, String key) {
        try {
            storage.delete(key);
        } catch (IOException | RuntimeException ex) {
            try {
                separate.executeWithoutResult(tx -> {
                    var task = new PendingImageDeletionEntity(memberId, key, LocalDateTime.now());
                    task.failed(LocalDateTime.now());
                    pending.save(task);
                    log.warn("롤백 사진 삭제 재시도 task={} cause={}", task.id(), ex.getClass().getSimpleName());
                });
            } catch (RuntimeException failed) {
                log.error("롤백 사진 수동 점검 필요 cause={}", failed.getClass().getSimpleName());
            }
        }
    }
}
