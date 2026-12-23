-- MySQL 8.4 / InnoDB. Spring Data JPA Auditing supplies both timestamps on insert.
-- Only primary keys, unique constraints and foreign keys require indexes in V1.

CREATE TABLE members (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    provider         VARCHAR(20)  NOT NULL,
    provider_user_id VARCHAR(255) COLLATE utf8mb4_0900_bin NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_members_provider_user UNIQUE (provider, provider_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE clothes (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    member_id              BIGINT        NOT NULL,
    name                   VARCHAR(100)  NOT NULL,
    category               VARCHAR(20)   NOT NULL,
    brand                  VARCHAR(100)  NULL,
    size_label             VARCHAR(30)   NULL,
    product_url            VARCHAR(2048) NULL,
    image_key              VARCHAR(255)  NULL,
    fit_status             VARCHAR(20)   NOT NULL DEFAULT 'UNRATED',
    dissatisfaction_reason VARCHAR(50)   NULL,

    length_cm              DECIMAL(4,1)  NULL,
    hem_width_cm           DECIMAL(4,1)  NULL,
    shoulder_width_cm      DECIMAL(4,1)  NULL,
    chest_width_cm         DECIMAL(4,1)  NULL,
    sleeve_length_cm       DECIMAL(4,1)  NULL,
    armhole_cm             DECIMAL(4,1)  NULL,
    waist_width_cm         DECIMAL(4,1)  NULL,
    hip_width_cm           DECIMAL(4,1)  NULL,
    thigh_width_cm         DECIMAL(4,1)  NULL,
    rise_cm                DECIMAL(4,1)  NULL,

    created_at             DATETIME(6)   NOT NULL,
    updated_at             DATETIME(6)   NOT NULL,
    deleted_at             DATETIME(6)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_clothes_member FOREIGN KEY (member_id)
        REFERENCES members (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE saved_products (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    member_id   BIGINT        NOT NULL,
    name        VARCHAR(200)  NOT NULL,
    category    VARCHAR(20)   NOT NULL,
    brand       VARCHAR(100)  NULL,
    product_url VARCHAR(2048) NULL,
    image_key   VARCHAR(255)  NULL,
    price       INT           NULL,
    created_at  DATETIME(6)   NOT NULL,
    updated_at  DATETIME(6)   NOT NULL,
    deleted_at  DATETIME(6)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_saved_products_member FOREIGN KEY (member_id)
        REFERENCES members (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE product_sizes (
    id                     BIGINT       NOT NULL AUTO_INCREMENT,
    saved_product_id       BIGINT       NOT NULL,
    size_label             VARCHAR(30)  NULL,
    -- Derive the unique key from the label on every insert and update.
    normalized_size_label  VARCHAR(30)  COLLATE utf8mb4_0900_bin
        GENERATED ALWAYS AS (NULLIF(UPPER(TRIM(size_label)), '')) STORED,

    length_cm              DECIMAL(4,1) NULL,
    hem_width_cm           DECIMAL(4,1) NULL,
    shoulder_width_cm      DECIMAL(4,1) NULL,
    chest_width_cm         DECIMAL(4,1) NULL,
    sleeve_length_cm       DECIMAL(4,1) NULL,
    armhole_cm             DECIMAL(4,1) NULL,
    waist_width_cm         DECIMAL(4,1) NULL,
    hip_width_cm           DECIMAL(4,1) NULL,
    thigh_width_cm         DECIMAL(4,1) NULL,
    rise_cm                DECIMAL(4,1) NULL,

    created_at             DATETIME(6)  NOT NULL,
    updated_at             DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_product_sizes_product_label UNIQUE (saved_product_id, normalized_size_label),
    CONSTRAINT fk_product_sizes_product FOREIGN KEY (saved_product_id)
        REFERENCES saved_products (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
