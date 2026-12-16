ALTER TABLE users
    ADD COLUMN avatar_storage_key VARCHAR(128) NULL,
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE refresh_tokens
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE customer_addresses (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    label VARCHAR(20) NOT NULL,
    contact_name VARCHAR(100) NOT NULL,
    contact_phone VARCHAR(20) NOT NULL,
    province_code VARCHAR(2) NOT NULL,
    province_name VARCHAR(100) NOT NULL,
    ward_code VARCHAR(5) NOT NULL,
    ward_name VARCHAR(100) NOT NULL,
    street_address VARCHAR(255) NOT NULL,
    notes VARCHAR(500) NULL,
    default_marker TINYINT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_customer_addresses_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_customer_addresses_default UNIQUE (user_id, default_marker),
    CONSTRAINT ck_customer_addresses_default CHECK (default_marker IS NULL OR default_marker = 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
