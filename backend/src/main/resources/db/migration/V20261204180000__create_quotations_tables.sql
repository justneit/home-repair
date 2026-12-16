-- Job discovery and quotations.
--
-- service_requests  gains the ASSIGNED status (a quotation was accepted), the selected worker, the
--                   accepted quotation and a counter of active (SUBMITTED) quotations. The counter is
--                   only changed while the request row is locked; requests with active quotations
--                   cannot be edited.
-- quotations        one row per submission by a worker. At most one SUBMITTED quotation per worker
--                   and request, and at most one ACCEPTED quotation per request (enforced by unique
--                   keys on generated columns). Prices are whole VND; commission is an estimate only.
-- quotation_events  append-only history with a full content snapshot per entry, so edits and the
--                   accepted version are preserved.

ALTER TABLE service_requests
    DROP CHECK ck_service_requests_status;

ALTER TABLE service_requests
    ADD COLUMN active_quotation_count     INT         NOT NULL DEFAULT 0,
    ADD COLUMN assigned_worker_profile_id BIGINT      NULL,
    ADD COLUMN accepted_quotation_id      BIGINT      NULL,
    ADD COLUMN assigned_at                DATETIME(6) NULL,
    ADD CONSTRAINT ck_service_requests_status CHECK (status IN ('OPEN', 'ASSIGNED', 'CANCELLED')),
    ADD CONSTRAINT ck_service_requests_active_quotation_count CHECK (active_quotation_count >= 0),
    ADD CONSTRAINT fk_service_requests_assigned_worker
        FOREIGN KEY (assigned_worker_profile_id) REFERENCES worker_profiles (id),
    ADD INDEX idx_service_requests_assigned_worker (assigned_worker_profile_id);

CREATE TABLE quotations
(
    id                       BIGINT        NOT NULL AUTO_INCREMENT,
    service_request_id       BIGINT        NOT NULL,
    worker_profile_id        BIGINT        NOT NULL,
    status                   VARCHAR(20)   NOT NULL,
    closed_reason            VARCHAR(30)   NULL,
    revision                 INT           NOT NULL,
    labor_cost               BIGINT        NOT NULL,
    material_cost            BIGINT        NOT NULL,
    inspection_fee           BIGINT        NULL,
    estimated_total          BIGINT        NOT NULL,
    commission_rate_bps      INT           NOT NULL,
    commission_amount        BIGINT        NOT NULL,
    worker_proceeds          BIGINT        NOT NULL,
    approach                 VARCHAR(2000) NOT NULL,
    appointment_date         DATE          NOT NULL,
    appointment_time         TIME          NOT NULL,
    duration_minutes         INT           NOT NULL,
    notes                    VARCHAR(1000) NULL,
    withdrawal_reason        VARCHAR(500)  NULL,
    submitted_at             DATETIME(6)   NOT NULL,
    updated_at               DATETIME(6)   NOT NULL,
    withdrawn_at             DATETIME(6)   NULL,
    accepted_at              DATETIME(6)   NULL,
    closed_at                DATETIME(6)   NULL,
    active_worker_profile_id BIGINT GENERATED ALWAYS AS
        (CASE WHEN status = 'SUBMITTED' THEN worker_profile_id END) STORED,
    accepted_request_id      BIGINT GENERATED ALWAYS AS
        (CASE WHEN status = 'ACCEPTED' THEN service_request_id END) STORED,
    CONSTRAINT pk_quotations PRIMARY KEY (id),
    CONSTRAINT uk_quotations_active_worker UNIQUE (service_request_id, active_worker_profile_id),
    CONSTRAINT uk_quotations_accepted_request UNIQUE (accepted_request_id),
    CONSTRAINT fk_quotations_request FOREIGN KEY (service_request_id) REFERENCES service_requests (id),
    CONSTRAINT fk_quotations_worker FOREIGN KEY (worker_profile_id) REFERENCES worker_profiles (id),
    CONSTRAINT ck_quotations_status
        CHECK (status IN ('SUBMITTED', 'WITHDRAWN', 'ACCEPTED', 'CLOSED')),
    CONSTRAINT ck_quotations_closed_reason
        CHECK (closed_reason IS NULL OR closed_reason IN ('ANOTHER_ACCEPTED', 'REQUEST_CANCELLED')),
    CONSTRAINT ck_quotations_amounts
        CHECK (labor_cost > 0 AND material_cost >= 0
            AND (inspection_fee IS NULL OR inspection_fee >= 0)
            AND estimated_total = labor_cost + material_cost
            AND commission_amount >= 0 AND worker_proceeds = estimated_total - commission_amount),
    CONSTRAINT ck_quotations_commission_rate CHECK (commission_rate_bps BETWEEN 0 AND 10000),
    CONSTRAINT ck_quotations_duration CHECK (duration_minutes > 0),
    CONSTRAINT ck_quotations_revision CHECK (revision >= 1),
    INDEX idx_quotations_worker_submitted (worker_profile_id, submitted_at),
    INDEX idx_quotations_request_status (service_request_id, status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

ALTER TABLE service_requests
    ADD CONSTRAINT fk_service_requests_accepted_quotation
        FOREIGN KEY (accepted_quotation_id) REFERENCES quotations (id);

CREATE TABLE quotation_events
(
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    quotation_id     BIGINT        NOT NULL,
    action           VARCHAR(20)   NOT NULL,
    from_status      VARCHAR(20)   NULL,
    to_status        VARCHAR(20)   NOT NULL,
    revision         INT           NOT NULL,
    labor_cost       BIGINT        NOT NULL,
    material_cost    BIGINT        NOT NULL,
    inspection_fee   BIGINT        NULL,
    estimated_total  BIGINT        NOT NULL,
    approach         VARCHAR(2000) NOT NULL,
    appointment_date DATE          NOT NULL,
    appointment_time TIME          NOT NULL,
    duration_minutes INT           NOT NULL,
    notes            VARCHAR(1000) NULL,
    note             VARCHAR(500)  NULL,
    actor_id         BIGINT        NULL,
    created_at       DATETIME(6)   NOT NULL,
    CONSTRAINT pk_quotation_events PRIMARY KEY (id),
    CONSTRAINT fk_quotation_events_quotation FOREIGN KEY (quotation_id) REFERENCES quotations (id),
    CONSTRAINT fk_quotation_events_actor FOREIGN KEY (actor_id) REFERENCES users (id),
    CONSTRAINT ck_quotation_events_action
        CHECK (action IN ('SUBMITTED', 'UPDATED', 'WITHDRAWN', 'ACCEPTED', 'CLOSED')),
    INDEX idx_quotation_events_quotation (quotation_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
