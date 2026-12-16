-- One-time email verification codes sent before an account is created.
-- The 6-digit code and the verification token are stored only as SHA-256 hashes.
-- Flow: send code -> verify code (issues a single-use token) -> registration consumes the token.
CREATE TABLE email_verifications
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    email            VARCHAR(255) NOT NULL,
    code_hash        VARCHAR(64)  NOT NULL,
    expires_at       DATETIME(6)  NOT NULL,
    failed_attempts  INT          NOT NULL,
    verified_at      DATETIME(6)  NULL,
    token_hash       VARCHAR(64)  NULL,
    token_expires_at DATETIME(6)  NULL,
    consumed_at      DATETIME(6)  NULL,
    created_at       DATETIME(6)  NOT NULL,
    CONSTRAINT pk_email_verifications PRIMARY KEY (id),
    CONSTRAINT uk_email_verifications_token_hash UNIQUE (token_hash),
    INDEX idx_email_verifications_email_created (email, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
