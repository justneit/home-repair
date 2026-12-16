ALTER TABLE worker_profiles
    ADD COLUMN approved_application_id BIGINT NULL,
    ADD COLUMN professional_introduction VARCHAR(2000) NULL,
    ADD COLUMN availability VARCHAR(20) NOT NULL DEFAULT 'UNAVAILABLE',
    ADD CONSTRAINT fk_worker_profiles_approved_application
        FOREIGN KEY (approved_application_id) REFERENCES worker_verification_applications (id),
    ADD CONSTRAINT ck_worker_profiles_availability CHECK (availability IN ('AVAILABLE', 'UNAVAILABLE')),
    ADD INDEX idx_worker_profiles_discovery (verification_status, availability);

UPDATE worker_profiles
SET approved_application_id = current_application_id
WHERE verification_status = 'APPROVED';

CREATE TABLE worker_service_areas
(
    worker_profile_id BIGINT     NOT NULL,
    province_code     VARCHAR(2) NOT NULL,
    ward_code         VARCHAR(5) NOT NULL,
    PRIMARY KEY (worker_profile_id, province_code, ward_code),
    INDEX idx_worker_service_areas_location (province_code, ward_code),
    CONSTRAINT fk_worker_service_areas_profile
        FOREIGN KEY (worker_profile_id) REFERENCES worker_profiles (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE worker_portfolio_items
(
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    worker_profile_id BIGINT        NOT NULL,
    storage_key       VARCHAR(255)  NOT NULL,
    title             VARCHAR(100)  NOT NULL,
    description       VARCHAR(1000) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_worker_portfolio_items_profile (worker_profile_id, id),
    CONSTRAINT fk_worker_portfolio_items_profile
        FOREIGN KEY (worker_profile_id) REFERENCES worker_profiles (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
