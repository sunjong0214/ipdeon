-- Stop writers before migrating. Include soft-deleted parents; leave legacy columns intact.
CREATE TABLE clothing_measurements (
    id                    BIGINT NOT NULL AUTO_INCREMENT,
    clothing_id           BIGINT NOT NULL,
    part                  VARCHAR(32) NOT NULL,
    method                VARCHAR(20) NOT NULL,
    measurement_condition VARCHAR(32) NOT NULL DEFAULT 'DEFAULT',
    value_cm              DECIMAL(4,1) NULL,
    min_cm                DECIMAL(4,1) NULL,
    max_cm                DECIMAL(4,1) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_clothing_measurement FOREIGN KEY (clothing_id)
        REFERENCES clothes(id) ON DELETE RESTRICT,
    CONSTRAINT uq_clothing_measurement UNIQUE (clothing_id, part, method, measurement_condition),
    CONSTRAINT ck_clothing_measurement CHECK (
        (value_cm IS NOT NULL AND value_cm BETWEEN 0.1 AND 300.0 AND min_cm IS NULL AND max_cm IS NULL)
        OR (value_cm IS NULL AND min_cm IS NOT NULL AND max_cm IS NOT NULL
            AND min_cm >= 0.1 AND min_cm <= max_cm AND max_cm <= 300.0)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE product_size_measurements (
    id                    BIGINT NOT NULL AUTO_INCREMENT,
    product_size_id       BIGINT NOT NULL,
    part                  VARCHAR(32) NOT NULL,
    method                VARCHAR(20) NOT NULL,
    measurement_condition VARCHAR(32) NOT NULL DEFAULT 'DEFAULT',
    value_cm              DECIMAL(4,1) NULL,
    min_cm                DECIMAL(4,1) NULL,
    max_cm                DECIMAL(4,1) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_product_size_measurement FOREIGN KEY (product_size_id)
        REFERENCES product_sizes(id) ON DELETE RESTRICT,
    CONSTRAINT uq_product_size_measurement UNIQUE (product_size_id, part, method, measurement_condition),
    CONSTRAINT ck_product_size_measurement CHECK (
        (value_cm IS NOT NULL AND value_cm BETWEEN 0.1 AND 300.0 AND min_cm IS NULL AND max_cm IS NULL)
        OR (value_cm IS NULL AND min_cm IS NOT NULL AND max_cm IS NOT NULL
            AND min_cm >= 0.1 AND min_cm <= max_cm AND max_cm <= 300.0)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

-- Unpivot the legacy columns once. Keep source precision until after verification.
CREATE TEMPORARY TABLE legacy_measurements AS
SELECT source_kind, parent_id, part, method, cm
FROM (
    SELECT 'clothing' AS source_kind, id AS parent_id, 'LENGTH' AS part, 'LENGTH' AS method, length_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'HEM' AS part, 'FLAT' AS method, hem_width_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'SHOULDER' AS part, 'WIDTH' AS method, shoulder_width_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'CHEST' AS part, 'FLAT' AS method, chest_width_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'SLEEVE' AS part, 'LENGTH' AS method, sleeve_length_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'ARMHOLE' AS part, 'LENGTH' AS method, armhole_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'WAIST' AS part, 'FLAT' AS method, waist_width_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'HIP' AS part, 'FLAT' AS method, hip_width_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'THIGH' AS part, 'FLAT' AS method, thigh_width_cm AS cm FROM clothes
    UNION ALL
    SELECT 'clothing' AS source_kind, id AS parent_id, 'RISE' AS part, 'LENGTH' AS method, rise_cm AS cm FROM clothes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'LENGTH' AS part, 'LENGTH' AS method, length_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'HEM' AS part, 'FLAT' AS method, hem_width_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'SHOULDER' AS part, 'WIDTH' AS method, shoulder_width_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'CHEST' AS part, 'FLAT' AS method, chest_width_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'SLEEVE' AS part, 'LENGTH' AS method, sleeve_length_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'ARMHOLE' AS part, 'LENGTH' AS method, armhole_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'WAIST' AS part, 'FLAT' AS method, waist_width_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'HIP' AS part, 'FLAT' AS method, hip_width_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'THIGH' AS part, 'FLAT' AS method, thigh_width_cm AS cm FROM product_sizes
    UNION ALL
    SELECT 'product_size' AS source_kind, id AS parent_id, 'RISE' AS part, 'LENGTH' AS method, rise_cm AS cm FROM product_sizes
) measurements
WHERE cm IS NOT NULL;

CREATE TEMPORARY TABLE measurement_verification (
    matched BOOLEAN NOT NULL CHECK (matched = TRUE)
);

INSERT INTO clothing_measurements (clothing_id, part, method, value_cm)
SELECT parent_id, part, method, cm FROM legacy_measurements WHERE source_kind = 'clothing';

-- The unique key makes each match one-to-one. Count equality also rejects extra rows.
INSERT INTO measurement_verification (matched)
SELECT COUNT(*) = COUNT(m.id) AND COUNT(*) = (SELECT COUNT(*) FROM clothing_measurements)
FROM legacy_measurements l
LEFT JOIN clothing_measurements m ON m.clothing_id = l.parent_id
    AND m.part = l.part AND m.method = l.method AND m.measurement_condition = 'DEFAULT'
    AND m.value_cm = l.cm AND m.min_cm IS NULL AND m.max_cm IS NULL
WHERE l.source_kind = 'clothing';

INSERT INTO product_size_measurements (product_size_id, part, method, value_cm)
SELECT parent_id, part, method, cm FROM legacy_measurements WHERE source_kind = 'product_size';

-- The unique key makes each match one-to-one. Count equality also rejects extra rows.
INSERT INTO measurement_verification (matched)
SELECT COUNT(*) = COUNT(m.id) AND COUNT(*) = (SELECT COUNT(*) FROM product_size_measurements)
FROM legacy_measurements l
LEFT JOIN product_size_measurements m ON m.product_size_id = l.parent_id
    AND m.part = l.part AND m.method = l.method AND m.measurement_condition = 'DEFAULT'
    AND m.value_cm = l.cm AND m.min_cm IS NULL AND m.max_cm IS NULL
WHERE l.source_kind = 'product_size';

DROP TEMPORARY TABLE measurement_verification, legacy_measurements;
