-- Worker verification. Account status (users.status) and verification status are independent.
--
-- worker_profiles                  one row per WORKER account; holds the current verification status
-- worker_verification_applications one row per submission; an immutable snapshot of what was submitted
--                                  plus the review outcome. Resubmissions create new rows.
-- worker_verification_documents    uploaded files (stored on the local filesystem, never public)
-- worker_verification_events       append-only decision history (submit, approve, reject, revoke)

CREATE TABLE worker_profiles
(
    id                     BIGINT      NOT NULL AUTO_INCREMENT,
    user_id                BIGINT      NOT NULL,
    verification_status    VARCHAR(20) NOT NULL,
    current_application_id BIGINT      NULL,
    approved_at            DATETIME(6) NULL,
    created_at             DATETIME(6) NOT NULL,
    updated_at             DATETIME(6) NOT NULL,
    CONSTRAINT pk_worker_profiles PRIMARY KEY (id),
    CONSTRAINT uk_worker_profiles_user_id UNIQUE (user_id),
    CONSTRAINT fk_worker_profiles_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_worker_profiles_verification_status
        CHECK (verification_status IN ('UNVERIFIED', 'PENDING', 'APPROVED', 'REJECTED', 'REVOKED')),
    INDEX idx_worker_profiles_verification_status (verification_status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE worker_verification_applications
(
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    worker_profile_id   BIGINT        NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    full_name           VARCHAR(100)  NOT NULL,
    date_of_birth       DATE          NOT NULL,
    residential_address VARCHAR(255)  NOT NULL,
    years_of_experience INT           NOT NULL,
    introduction        VARCHAR(2000) NOT NULL,
    consent_given_at    DATETIME(6)   NOT NULL,
    submitted_at        DATETIME(6)   NOT NULL,
    reviewed_by         BIGINT        NULL,
    reviewed_at         DATETIME(6)   NULL,
    rejection_reason    VARCHAR(1000) NULL,
    revoked_by          BIGINT        NULL,
    revoked_at          DATETIME(6)   NULL,
    revocation_reason   VARCHAR(1000) NULL,
    created_at          DATETIME(6)   NOT NULL,
    updated_at          DATETIME(6)   NOT NULL,
    CONSTRAINT pk_worker_verification_applications PRIMARY KEY (id),
    CONSTRAINT fk_worker_verification_applications_profile
        FOREIGN KEY (worker_profile_id) REFERENCES worker_profiles (id),
    CONSTRAINT fk_worker_verification_applications_reviewed_by
        FOREIGN KEY (reviewed_by) REFERENCES users (id),
    CONSTRAINT fk_worker_verification_applications_revoked_by
        FOREIGN KEY (revoked_by) REFERENCES users (id),
    CONSTRAINT ck_worker_verification_applications_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'REVOKED')),
    CONSTRAINT ck_worker_verification_applications_experience
        CHECK (years_of_experience BETWEEN 0 AND 60),
    INDEX idx_worker_verification_applications_profile (worker_profile_id),
    INDEX idx_worker_verification_applications_status_submitted (status, submitted_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

ALTER TABLE worker_profiles
    ADD CONSTRAINT fk_worker_profiles_current_application
        FOREIGN KEY (current_application_id) REFERENCES worker_verification_applications (id);

CREATE TABLE worker_application_categories
(
    application_id BIGINT NOT NULL,
    category_id    BIGINT NOT NULL,
    CONSTRAINT pk_worker_application_categories PRIMARY KEY (application_id, category_id),
    CONSTRAINT fk_worker_application_categories_application
        FOREIGN KEY (application_id) REFERENCES worker_verification_applications (id),
    CONSTRAINT fk_worker_application_categories_category
        FOREIGN KEY (category_id) REFERENCES service_categories (id),
    INDEX idx_worker_application_categories_category (category_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE worker_application_service_areas
(
    application_id BIGINT       NOT NULL,
    sort_order     INT          NOT NULL,
    area           VARCHAR(100) NOT NULL,
    CONSTRAINT pk_worker_application_service_areas PRIMARY KEY (application_id, sort_order),
    CONSTRAINT fk_worker_application_service_areas_application
        FOREIGN KEY (application_id) REFERENCES worker_verification_applications (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- storage_key is a server-generated path relative to the storage root. It is not unique: a
-- resubmission may keep a file from the previous application, so two rows can point to one file.
CREATE TABLE worker_verification_documents
(
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    application_id    BIGINT       NOT NULL,
    document_type     VARCHAR(30)  NOT NULL,
    storage_key       VARCHAR(255) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type      VARCHAR(100) NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    CONSTRAINT pk_worker_verification_documents PRIMARY KEY (id),
    CONSTRAINT fk_worker_verification_documents_application
        FOREIGN KEY (application_id) REFERENCES worker_verification_applications (id),
    CONSTRAINT ck_worker_verification_documents_type
        CHECK (document_type IN ('PROFILE_PHOTO', 'ID_CARD_FRONT', 'ID_CARD_BACK', 'PORTRAIT', 'CERTIFICATE')),
    INDEX idx_worker_verification_documents_application (application_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE worker_verification_events
(
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    worker_profile_id BIGINT        NOT NULL,
    application_id    BIGINT        NULL,
    action            VARCHAR(20)   NOT NULL,
    from_status       VARCHAR(20)   NOT NULL,
    to_status         VARCHAR(20)   NOT NULL,
    reason            VARCHAR(1000) NULL,
    actor_id          BIGINT        NULL,
    created_at        DATETIME(6)   NOT NULL,
    CONSTRAINT pk_worker_verification_events PRIMARY KEY (id),
    CONSTRAINT fk_worker_verification_events_profile
        FOREIGN KEY (worker_profile_id) REFERENCES worker_profiles (id),
    CONSTRAINT fk_worker_verification_events_application
        FOREIGN KEY (application_id) REFERENCES worker_verification_applications (id),
    CONSTRAINT fk_worker_verification_events_actor
        FOREIGN KEY (actor_id) REFERENCES users (id),
    CONSTRAINT ck_worker_verification_events_action
        CHECK (action IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'REVOKED')),
    INDEX idx_worker_verification_events_profile_created (worker_profile_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
