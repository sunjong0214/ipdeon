-- Record the old storage key in the transaction that detaches it.
-- A row stays pending until the object is confirmed absent.
CREATE TABLE pending_image_deletions (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    member_id        BIGINT       NOT NULL,
    image_key        VARCHAR(255) COLLATE utf8mb4_0900_bin NOT NULL,
    retry_count      INT          NOT NULL DEFAULT 0,
    next_attempt_at  DATETIME(6)  NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_pending_image_deletions_key UNIQUE (image_key),
    CONSTRAINT fk_pending_image_deletions_member FOREIGN KEY (member_id)
        REFERENCES members (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
