-- Automated identity checks (eKYC) of worker verification applications. The result only supports
-- the administrator, who still takes the decision. See docs/worker-verification.md.

ALTER TABLE worker_verification_documents
    DROP CHECK ck_worker_verification_documents_type,
    ADD CONSTRAINT ck_worker_verification_documents_type
        CHECK (document_type IN ('PROFILE_PHOTO', 'ID_CARD_FRONT', 'ID_CARD_BACK', 'PORTRAIT', 'FACE_VIDEO',
                                 'CERTIFICATE'));

-- One row per application that was submitted while eKYC was enabled; also the work queue of the
-- background job. The identity number itself is never stored: id_number_hash is a keyed HMAC that
-- only allows finding the same number again.
CREATE TABLE worker_ekyc_checks
(
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    application_id    BIGINT       NOT NULL,
    provider          VARCHAR(20)  NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    outcome           VARCHAR(20)  NULL,
    issues            VARCHAR(500) NOT NULL DEFAULT '',
    attempts          INT          NOT NULL DEFAULT 0,
    next_attempt_at   DATETIME(6)  NOT NULL,
    last_attempt_at   DATETIME(6)  NULL,
    id_number_hash    CHAR(64)     NULL,
    id_number_last4   CHAR(4)      NULL,
    ocr_full_name     VARCHAR(100) NULL,
    ocr_date_of_birth DATE         NULL,
    ocr_expiry_date   DATE         NULL,
    face_similarity   DECIMAL(5, 2) NULL,
    created_at        DATETIME(6)  NOT NULL,
    completed_at      DATETIME(6)  NULL,
    CONSTRAINT pk_worker_ekyc_checks PRIMARY KEY (id),
    CONSTRAINT uk_worker_ekyc_checks_application UNIQUE (application_id),
    CONSTRAINT fk_worker_ekyc_checks_application
        FOREIGN KEY (application_id) REFERENCES worker_verification_applications (id),
    CONSTRAINT ck_worker_ekyc_checks_provider CHECK (provider IN ('FPT', 'MOCK')),
    CONSTRAINT ck_worker_ekyc_checks_status
        CHECK (status IN ('QUEUED', 'RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED')),
    CONSTRAINT ck_worker_ekyc_checks_outcome
        CHECK ((status = 'COMPLETED') = (outcome IS NOT NULL)
            AND (outcome IS NULL OR outcome IN ('PASS', 'REVIEW', 'FAIL'))),
    INDEX idx_worker_ekyc_checks_queue (status, next_attempt_at),
    INDEX idx_worker_ekyc_checks_id_number (id_number_hash),
    INDEX idx_worker_ekyc_checks_last_attempt (last_attempt_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
