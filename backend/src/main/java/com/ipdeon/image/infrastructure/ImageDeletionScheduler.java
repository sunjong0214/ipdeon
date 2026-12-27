package com.ipdeon.image.infrastructure;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ipdeon.image.application.ImageDeletionService;

@Component
public class ImageDeletionScheduler implements ApplicationRunner {
    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ConditionalOnProperty(name = "ipdeon.images.scheduling", matchIfMissing = true)
    static class Scheduling {}

    private static final Logger log = LoggerFactory.getLogger(ImageDeletionScheduler.class);
    private final PendingImageDeletionRepository pending;
    private final ImageDeletionService deletions;
    private final JdbcTemplate jdbc;

    public ImageDeletionScheduler(PendingImageDeletionRepository pending, ImageDeletionService deletions,
                                  JdbcTemplate jdbc) {
        this.pending = pending;
        this.deletions = deletions;
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        // 사진 기능 도입 전에 논리 삭제한 행은 운영자가 저장 위치와 소유 관계를 확인한다.
        var counts = jdbc.queryForMap("""
                SELECT COUNT(*) AS remaining, COUNT(CASE WHEN
                    EXISTS (SELECT 1 FROM clothes c WHERE c.image_key = d.image_key AND c.id <> d.id)
                    OR EXISTS (SELECT 1 FROM saved_products p WHERE p.image_key = d.image_key)
                    THEN 1 END) AS shared_keys
                FROM clothes d WHERE d.deleted_at IS NOT NULL AND d.image_key IS NOT NULL
                """);
        if (((Number) counts.get("remaining")).longValue() > 0) {
            log.warn("삭제된 옷의 사진 수동 확인 필요 count={} shared={}", counts.get("remaining"), counts.get("shared_keys"));
        }
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void retry() {
        var tasks = pending.findTop50ByNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(LocalDateTime.now());
        for (var task : tasks) deletions.attempt(task.id());
    }
}
