-- A write intent survives a rolled-back upload. Purge jobs survive member deletion.
-- Owner is cleared when the deletion commits, so a member FK would not apply.
CREATE TABLE image_operations (
    image_key VARCHAR(255) COLLATE utf8mb4_0900_bin NOT NULL,
    member_id BIGINT NULL,
    action VARCHAR(12) NOT NULL,
    PRIMARY KEY (image_key),
    KEY ix_image_operations_owner (member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
