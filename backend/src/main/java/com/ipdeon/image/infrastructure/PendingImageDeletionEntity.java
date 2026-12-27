package com.ipdeon.image.infrastructure;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.ipdeon.common.persistence.BaseTimeEntity;

@Entity
@Table(name = "pending_image_deletions")
public class PendingImageDeletionEntity extends BaseTimeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long memberId;
    private String imageKey;
    private int retryCount;
    private LocalDateTime nextAttemptAt;

    protected PendingImageDeletionEntity() {}

    public PendingImageDeletionEntity(long memberId, String key, LocalDateTime now) {
        this.memberId = memberId;
        this.imageKey = key;
        this.nextAttemptAt = now;
    }

    public long id() { return id; }
    public String imageKey() { return imageKey; }
    public boolean due(LocalDateTime now) { return !nextAttemptAt.isAfter(now); }

    public int failed(LocalDateTime now) {
        retryCount++;
        int delay = switch (retryCount) {
            case 1 -> 1;
            case 2 -> 5;
            case 3 -> 15;
            default -> 60;
        };
        nextAttemptAt = now.plusMinutes(delay);
        return retryCount;
    }
}
