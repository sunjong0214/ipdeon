package com.ipdeon.image.infrastructure;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface PendingImageDeletionRepository extends Repository<PendingImageDeletionEntity, Long> {
    PendingImageDeletionEntity save(PendingImageDeletionEntity entry);
    void delete(PendingImageDeletionEntity entry);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PendingImageDeletionEntity> findLockedById(long id);

    List<Task> findTop50ByNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(LocalDateTime now);

    @Query(value = """
            SELECT EXISTS(SELECT 1 FROM clothes WHERE image_key = ?1)
                OR EXISTS(SELECT 1 FROM saved_products WHERE image_key = ?1)
            """, nativeQuery = true)
    int referenceExists(String imageKey);

    record Task(Long id) {}
}
