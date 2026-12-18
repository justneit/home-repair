-- Centralized administration (Phase 12): immutable admin audit log, account sanctions, dispute
-- cases with evidence, versioned system settings and the administrative booking cancellation.
--
-- admin_audit_logs          append-only record of every sensitive administrative action and of
--                           access to restricted dispute evidence. The application has no update or
--                           delete path. Existing admin records of other modules are copied below.
-- user_account_actions      suspensions, restorations and warnings with their mandatory reason.
-- dispute_cases             one complaint about one booking. At most one active case per booking
--                           and category (active_key). Links the payment dispute it opened.
-- dispute_case_entries      timeline: statements, evidence, admin requests, status changes and the
--                           resolution. visibility limits who can read an entry.
-- dispute_case_attachments  private evidence images (served to the uploader and admins only).
-- system_settings           current value of an administrator-managed operational setting. A key
--                           without a row uses the configured default.
-- system_setting_changes    history: previous and new value, reason, admin and effective time.

CREATE TABLE admin_audit_logs
(
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    admin_id      BIGINT        NULL,
    actor_role    VARCHAR(20)   NOT NULL,
    action        VARCHAR(60)   NOT NULL,
    category      VARCHAR(30)   NOT NULL,
    resource_type VARCHAR(40)   NOT NULL,
    resource_id   BIGINT        NULL,
    reason        VARCHAR(1000) NULL,
    before_value  VARCHAR(4000) NULL,
    after_value   VARCHAR(4000) NULL,
    outcome       VARCHAR(30)   NOT NULL,
    source        VARCHAR(30)   NOT NULL,
    created_at    DATETIME(6)   NOT NULL,
    CONSTRAINT pk_admin_audit_logs PRIMARY KEY (id),
    CONSTRAINT fk_admin_audit_logs_admin FOREIGN KEY (admin_id) REFERENCES users (id),
    CONSTRAINT ck_admin_audit_logs_category CHECK (category IN
        ('ACCOUNT', 'VERIFICATION', 'CATEGORY', 'BOOKING', 'DISPUTE', 'FINANCE', 'REVIEW', 'POLICY',
         'EVIDENCE')),
    INDEX idx_admin_audit_logs_created (created_at, id),
    INDEX idx_admin_audit_logs_category (category, created_at),
    INDEX idx_admin_audit_logs_resource (resource_type, resource_id),
    INDEX idx_admin_audit_logs_admin (admin_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- Earlier administrative records stay in their tables; copies make the central log complete.
INSERT INTO admin_audit_logs
    (admin_id, actor_role, action, category, resource_type, resource_id, reason, after_value, outcome,
     source, created_at)
SELECT actor_id, 'ADMIN', action, CASE WHEN action = 'POLICY_CHANGED' THEN 'POLICY' ELSE 'FINANCE' END,
       target_type, target_id, reason, details, 'SUCCESS', 'FINANCE_AUDIT', created_at
FROM finance_audit_logs
WHERE actor_role = 'ADMIN';

INSERT INTO admin_audit_logs
    (admin_id, actor_role, action, category, resource_type, resource_id, reason, before_value,
     after_value, outcome, source, created_at)
SELECT e.actor_id, 'ADMIN', CONCAT('WORKER_VERIFICATION_', e.action), 'VERIFICATION',
       'WORKER_APPLICATION', e.application_id, e.reason, e.from_status, e.to_status, e.action,
       'VERIFICATION_EVENTS', e.created_at
FROM worker_verification_events e
JOIN users u ON u.id = e.actor_id AND u.role = 'ADMIN'
WHERE e.action IN ('APPROVED', 'REJECTED', 'REVOKED');

INSERT INTO admin_audit_logs
    (admin_id, actor_role, action, category, resource_type, resource_id, outcome, source, created_at)
SELECT admin_id, 'ADMIN', CONCAT('DISPUTE_EVIDENCE_', operation), 'EVIDENCE', 'BOOKING', booking_id,
       'SUCCESS', 'CHAT_DISPUTE_ACCESS', accessed_at
FROM chat_dispute_access;

INSERT INTO admin_audit_logs
    (admin_id, actor_role, action, category, resource_type, resource_id, reason, after_value, outcome,
     source, created_at)
SELECT actor_id, 'ADMIN', CONCAT('REVIEW_', action), 'REVIEW', 'REVIEW', review_id, reason,
       CONCAT('target=', target), action, 'REVIEW_EVENTS', created_at
FROM review_events
WHERE action IN ('HIDE', 'RESTORE', 'DISMISS');

CREATE TABLE dispute_cases
(
    id                      BIGINT        NOT NULL AUTO_INCREMENT,
    booking_id              BIGINT        NOT NULL,
    service_request_id      BIGINT        NOT NULL,
    customer_id             BIGINT        NOT NULL,
    worker_user_id          BIGINT        NOT NULL,
    opened_by_id            BIGINT        NOT NULL,
    opened_by_role          VARCHAR(20)   NOT NULL,
    category                VARCHAR(30)   NOT NULL,
    description             VARCHAR(2000) NOT NULL,
    desired_outcome         VARCHAR(500)  NULL,
    status                  VARCHAR(20)   NOT NULL,
    booking_status_at_open  VARCHAR(30)   NOT NULL,
    service_suspended       BOOLEAN       NOT NULL DEFAULT FALSE,
    payment_dispute_id      BIGINT        NULL,
    evidence_requested_from VARCHAR(20)   NULL,
    evidence_due_at         DATETIME(6)   NULL,
    assigned_admin_id       BIGINT        NULL,
    outcome                 VARCHAR(20)   NULL,
    resolution_summary      VARCHAR(1000) NULL,
    resolution_actions      VARCHAR(2000) NULL,
    resolved_by_id          BIGINT        NULL,
    resolved_at             DATETIME(6)   NULL,
    closed_at               DATETIME(6)   NULL,
    revision                INT           NOT NULL DEFAULT 0,
    created_at              DATETIME(6)   NOT NULL,
    updated_at              DATETIME(6)   NOT NULL,
    active_key              VARCHAR(60) GENERATED ALWAYS AS
        (CASE WHEN status IN ('OPEN', 'UNDER_REVIEW', 'AWAITING_EVIDENCE')
              THEN CONCAT(booking_id, ':', category) END) STORED,
    CONSTRAINT pk_dispute_cases PRIMARY KEY (id),
    CONSTRAINT uk_dispute_cases_active UNIQUE (active_key),
    CONSTRAINT fk_dispute_cases_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_dispute_cases_request FOREIGN KEY (service_request_id) REFERENCES service_requests (id),
    CONSTRAINT fk_dispute_cases_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_dispute_cases_worker FOREIGN KEY (worker_user_id) REFERENCES users (id),
    CONSTRAINT fk_dispute_cases_opened_by FOREIGN KEY (opened_by_id) REFERENCES users (id),
    CONSTRAINT fk_dispute_cases_payment FOREIGN KEY (payment_dispute_id) REFERENCES payment_disputes (id),
    CONSTRAINT fk_dispute_cases_assigned FOREIGN KEY (assigned_admin_id) REFERENCES users (id),
    CONSTRAINT fk_dispute_cases_resolved_by FOREIGN KEY (resolved_by_id) REFERENCES users (id),
    CONSTRAINT ck_dispute_cases_role CHECK (opened_by_role IN ('CUSTOMER', 'WORKER')),
    CONSTRAINT ck_dispute_cases_category CHECK (category IN
        ('LATE_ARRIVAL', 'NO_SHOW', 'POOR_QUALITY', 'INCOMPLETE_SERVICE', 'UNAUTHORIZED_CHARGE',
         'PROPERTY_DAMAGE', 'PAYMENT_REFUSAL', 'CASH_PAYMENT', 'REFUND', 'INAPPROPRIATE_BEHAVIOR',
         'OTHER')),
    CONSTRAINT ck_dispute_cases_status CHECK (status IN
        ('OPEN', 'UNDER_REVIEW', 'AWAITING_EVIDENCE', 'RESOLVED', 'CLOSED', 'WITHDRAWN')),
    CONSTRAINT ck_dispute_cases_evidence_from
        CHECK (evidence_requested_from IS NULL OR evidence_requested_from IN ('CUSTOMER', 'WORKER', 'BOTH')),
    CONSTRAINT ck_dispute_cases_outcome
        CHECK (outcome IS NULL OR outcome IN ('UPHELD', 'PARTIALLY_UPHELD', 'DISMISSED')),
    INDEX idx_dispute_cases_status (status, created_at),
    INDEX idx_dispute_cases_booking (booking_id, id),
    INDEX idx_dispute_cases_customer (customer_id, id),
    INDEX idx_dispute_cases_worker (worker_user_id, id),
    INDEX idx_dispute_cases_category (category, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE dispute_case_entries
(
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    case_id     BIGINT        NOT NULL,
    author_id   BIGINT        NULL,
    author_role VARCHAR(20)   NOT NULL,
    kind        VARCHAR(30)   NOT NULL,
    visibility  VARCHAR(20)   NOT NULL,
    body        VARCHAR(2000) NULL,
    from_status VARCHAR(20)   NULL,
    to_status   VARCHAR(20)   NULL,
    created_at  DATETIME(6)   NOT NULL,
    CONSTRAINT pk_dispute_case_entries PRIMARY KEY (id),
    CONSTRAINT fk_dispute_case_entries_case FOREIGN KEY (case_id) REFERENCES dispute_cases (id),
    CONSTRAINT fk_dispute_case_entries_author FOREIGN KEY (author_id) REFERENCES users (id),
    CONSTRAINT ck_dispute_case_entries_role CHECK (author_role IN ('CUSTOMER', 'WORKER', 'ADMIN', 'SYSTEM')),
    CONSTRAINT ck_dispute_case_entries_kind CHECK (kind IN
        ('SUBMITTED', 'STATEMENT', 'EVIDENCE_REQUEST', 'ADMIN_NOTE', 'STATUS_CHANGE', 'RESOLUTION')),
    CONSTRAINT ck_dispute_case_entries_visibility CHECK (visibility IN ('ALL', 'CUSTOMER', 'WORKER', 'ADMIN')),
    INDEX idx_dispute_case_entries_case (case_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE dispute_case_attachments
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    case_id        BIGINT       NOT NULL,
    entry_id       BIGINT       NOT NULL,
    uploaded_by_id BIGINT       NOT NULL,
    storage_key    VARCHAR(128) NOT NULL,
    content_type   VARCHAR(50)  NOT NULL,
    size_bytes     BIGINT       NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    CONSTRAINT pk_dispute_case_attachments PRIMARY KEY (id),
    CONSTRAINT uk_dispute_case_attachments_key UNIQUE (storage_key),
    CONSTRAINT fk_dispute_case_attachments_case FOREIGN KEY (case_id) REFERENCES dispute_cases (id),
    CONSTRAINT fk_dispute_case_attachments_entry FOREIGN KEY (entry_id) REFERENCES dispute_case_entries (id),
    CONSTRAINT fk_dispute_case_attachments_user FOREIGN KEY (uploaded_by_id) REFERENCES users (id),
    INDEX idx_dispute_case_attachments_case (case_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_account_actions
(
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    user_id         BIGINT        NOT NULL,
    action          VARCHAR(20)   NOT NULL,
    reason          VARCHAR(1000) NOT NULL,
    admin_id        BIGINT        NOT NULL,
    dispute_case_id BIGINT        NULL,
    created_at      DATETIME(6)   NOT NULL,
    CONSTRAINT pk_user_account_actions PRIMARY KEY (id),
    CONSTRAINT fk_user_account_actions_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_account_actions_admin FOREIGN KEY (admin_id) REFERENCES users (id),
    CONSTRAINT fk_user_account_actions_case FOREIGN KEY (dispute_case_id) REFERENCES dispute_cases (id),
    CONSTRAINT ck_user_account_actions_action CHECK (action IN ('SUSPENDED', 'RESTORED', 'WARNING')),
    INDEX idx_user_account_actions_user (user_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE system_settings
(
    setting_key   VARCHAR(60)  NOT NULL,
    setting_value VARCHAR(100) NOT NULL,
    version       INT          NOT NULL,
    updated_by_id BIGINT       NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    CONSTRAINT pk_system_settings PRIMARY KEY (setting_key),
    CONSTRAINT fk_system_settings_admin FOREIGN KEY (updated_by_id) REFERENCES users (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE system_setting_changes
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    setting_key    VARCHAR(60)  NOT NULL,
    previous_value VARCHAR(100) NOT NULL,
    new_value      VARCHAR(100) NOT NULL,
    reason         VARCHAR(500) NOT NULL,
    admin_id       BIGINT       NOT NULL,
    effective_at   DATETIME(6)  NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    CONSTRAINT pk_system_setting_changes PRIMARY KEY (id),
    CONSTRAINT fk_system_setting_changes_admin FOREIGN KEY (admin_id) REFERENCES users (id),
    INDEX idx_system_setting_changes_key (setting_key, effective_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- Administrative cancellation of a booking before execution (e.g. a suspended account).
ALTER TABLE bookings
    DROP CHECK ck_bookings_closure_reason;

ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_closure_reason CHECK (closure_reason IS NULL OR closure_reason IN
        ('CUSTOMER_CANCELLED', 'WORKER_CANCELLED', 'CUSTOMER_NO_SHOW', 'WORKER_NO_SHOW',
         'UNABLE_TO_REPAIR', 'ADJUSTMENT_REJECTED', 'CUSTOMER_DECLINED', 'DISPUTE', 'ADMIN_CANCELLED'));

-- Report filters by period and status.
CREATE INDEX idx_users_role_created ON users (role, created_at);
CREATE INDEX idx_bookings_status_confirmed ON bookings (status, confirmed_at);
