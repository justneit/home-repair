-- Bookings and service execution.
--
-- bookings                   one row per accepted quotation (created in the accepting transaction).
--                            Keeps a snapshot of the schedule, the agreed (currently approved) price,
--                            the commission rate, and the customer's address/contact. A request has at
--                            most one booking that is not CANCELLED (uk_bookings_active_request); a
--                            request reopened after a worker cancellation gets a new booking, the old
--                            one is kept. starts_at/ends_at are UTC instants used for overlap checks;
--                            appointment_date/time are the Vietnam local values shown to users.
-- booking_events             append-only status and decision history (actor, role, reason, time).
-- booking_adjustments        price/scope revisions proposed by the assigned worker after inspection.
--                            Never applied without customer approval; every proposal is kept.
-- booking_reschedules        appointment changes proposed by either party, applied only after the
--                            other party accepts. At most one pending adjustment and one pending
--                            reschedule per booking (unique keys on generated columns).
-- booking_completion_reports completion reports (work performed, notes, warranty, price snapshot).
-- booking_completion_photos  optional before/after photos (private files, metadata stripped).
--
-- service_requests gains the execution statuses synchronized from the booking; quotations may be
-- closed with BOOKING_CANCELLED when a request is reopened after the worker cancelled.

ALTER TABLE service_requests
    DROP CHECK ck_service_requests_status;

ALTER TABLE service_requests
    ADD CONSTRAINT ck_service_requests_status CHECK (status IN
        ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'AWAITING_PAYMENT', 'COMPLETED', 'WORKER_CANCELLED',
         'CANCELLED', 'TERMINATED', 'DISPUTED'));

ALTER TABLE quotations
    DROP CHECK ck_quotations_closed_reason;

ALTER TABLE quotations
    ADD CONSTRAINT ck_quotations_closed_reason CHECK (closed_reason IS NULL OR closed_reason IN
        ('ANOTHER_ACCEPTED', 'REQUEST_CANCELLED', 'BOOKING_CANCELLED'));

CREATE TABLE bookings
(
    id                      BIGINT       NOT NULL AUTO_INCREMENT,
    service_request_id      BIGINT       NOT NULL,
    quotation_id            BIGINT       NOT NULL,
    worker_profile_id       BIGINT       NOT NULL,
    customer_id             BIGINT       NOT NULL,
    status                  VARCHAR(30)  NOT NULL,
    appointment_date        DATE         NOT NULL,
    appointment_time        TIME         NOT NULL,
    duration_minutes        INT          NOT NULL,
    starts_at               DATETIME(6)  NOT NULL,
    ends_at                 DATETIME(6)  NOT NULL,
    labor_cost              BIGINT       NOT NULL,
    material_cost           BIGINT       NOT NULL,
    inspection_fee          BIGINT       NULL,
    agreed_total            BIGINT       NOT NULL,
    price_version           INT          NOT NULL,
    commission_rate_bps     INT          NOT NULL,
    source_address_id       BIGINT       NULL,
    contact_name            VARCHAR(100) NOT NULL,
    contact_phone           VARCHAR(20)  NOT NULL,
    province_code           VARCHAR(2)   NOT NULL,
    province_name           VARCHAR(100) NOT NULL,
    ward_code               VARCHAR(5)   NOT NULL,
    ward_name               VARCHAR(100) NOT NULL,
    street_address          VARCHAR(255) NOT NULL,
    address_notes           VARCHAR(500) NULL,
    closure_reason          VARCHAR(30)  NULL,
    closure_note            VARCHAR(500) NULL,
    closed_by_id            BIGINT       NULL,
    closed_by_role          VARCHAR(20)  NULL,
    final_labor_cost        BIGINT       NULL,
    final_material_cost     BIGINT       NULL,
    inspection_fee_charged  BIGINT       NULL,
    final_total             BIGINT       NULL,
    commission_amount       BIGINT       NULL,
    worker_proceeds         BIGINT       NULL,
    payable_amount          BIGINT       NULL,
    payment_status          VARCHAR(20)  NOT NULL,
    confirmed_at            DATETIME(6)  NOT NULL,
    departed_at             DATETIME(6)  NULL,
    arrived_at              DATETIME(6)  NULL,
    started_at              DATETIME(6)  NULL,
    completion_submitted_at DATETIME(6)  NULL,
    customer_confirmed_at   DATETIME(6)  NULL,
    closed_at               DATETIME(6)  NULL,
    updated_at              DATETIME(6)  NOT NULL,
    active_request_id       BIGINT GENERATED ALWAYS AS
        (CASE WHEN status <> 'CANCELLED' THEN service_request_id END) STORED,
    CONSTRAINT pk_bookings PRIMARY KEY (id),
    CONSTRAINT uk_bookings_quotation UNIQUE (quotation_id),
    CONSTRAINT uk_bookings_active_request UNIQUE (active_request_id),
    CONSTRAINT fk_bookings_request FOREIGN KEY (service_request_id) REFERENCES service_requests (id),
    CONSTRAINT fk_bookings_quotation FOREIGN KEY (quotation_id) REFERENCES quotations (id),
    CONSTRAINT fk_bookings_worker FOREIGN KEY (worker_profile_id) REFERENCES worker_profiles (id),
    CONSTRAINT fk_bookings_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_bookings_closed_by FOREIGN KEY (closed_by_id) REFERENCES users (id),
    CONSTRAINT fk_bookings_source_address
        FOREIGN KEY (source_address_id) REFERENCES customer_addresses (id) ON DELETE SET NULL,
    CONSTRAINT ck_bookings_status CHECK (status IN
        ('CONFIRMED', 'ON_THE_WAY', 'ARRIVED', 'IN_PROGRESS', 'AWAITING_CONFIRMATION',
         'AWAITING_PAYMENT', 'COMPLETED', 'CANCELLED', 'TERMINATED', 'DISPUTED')),
    CONSTRAINT ck_bookings_closure_reason CHECK (closure_reason IS NULL OR closure_reason IN
        ('CUSTOMER_CANCELLED', 'WORKER_CANCELLED', 'CUSTOMER_NO_SHOW', 'WORKER_NO_SHOW',
         'UNABLE_TO_REPAIR', 'ADJUSTMENT_REJECTED', 'CUSTOMER_DECLINED', 'DISPUTE')),
    CONSTRAINT ck_bookings_closed_by_role
        CHECK (closed_by_role IS NULL OR closed_by_role IN ('CUSTOMER', 'WORKER', 'SYSTEM')),
    CONSTRAINT ck_bookings_payment_status
        CHECK (payment_status IN ('NOT_DUE', 'PENDING', 'NOT_REQUIRED', 'PAID')),
    CONSTRAINT ck_bookings_amounts
        CHECK (labor_cost > 0 AND material_cost >= 0
            AND (inspection_fee IS NULL OR inspection_fee >= 0)
            AND agreed_total = labor_cost + material_cost),
    CONSTRAINT ck_bookings_final_amounts
        CHECK (final_total IS NULL
            OR (final_total = final_labor_cost + final_material_cost
                AND worker_proceeds = final_total - commission_amount
                AND payable_amount = final_total)),
    CONSTRAINT ck_bookings_schedule CHECK (duration_minutes > 0 AND ends_at > starts_at),
    CONSTRAINT ck_bookings_commission_rate CHECK (commission_rate_bps BETWEEN 0 AND 10000),
    CONSTRAINT ck_bookings_price_version CHECK (price_version >= 1),
    INDEX idx_bookings_worker_schedule (worker_profile_id, starts_at),
    INDEX idx_bookings_worker_status (worker_profile_id, status),
    INDEX idx_bookings_request (service_request_id, id),
    INDEX idx_bookings_customer (customer_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE booking_events
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    booking_id  BIGINT       NOT NULL,
    action      VARCHAR(30)  NOT NULL,
    from_status VARCHAR(30)  NULL,
    to_status   VARCHAR(30)  NOT NULL,
    note        VARCHAR(1000) NULL,
    actor_id    BIGINT       NULL,
    actor_role  VARCHAR(20)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT pk_booking_events PRIMARY KEY (id),
    CONSTRAINT fk_booking_events_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_booking_events_actor FOREIGN KEY (actor_id) REFERENCES users (id),
    CONSTRAINT ck_booking_events_actor_role CHECK (actor_role IN ('CUSTOMER', 'WORKER', 'SYSTEM')),
    INDEX idx_booking_events_booking (booking_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE booking_adjustments
(
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    booking_id             BIGINT        NOT NULL,
    proposal_number        INT           NOT NULL,
    status                 VARCHAR(20)   NOT NULL,
    previous_labor_cost    BIGINT        NOT NULL,
    previous_material_cost BIGINT        NOT NULL,
    previous_total         BIGINT        NOT NULL,
    labor_cost             BIGINT        NOT NULL,
    material_cost          BIGINT        NOT NULL,
    total                  BIGINT        NOT NULL,
    reason                 VARCHAR(1000) NOT NULL,
    proposed_by_id         BIGINT        NOT NULL,
    proposed_at            DATETIME(6)   NOT NULL,
    decided_by_id          BIGINT        NULL,
    decided_at             DATETIME(6)   NULL,
    decision_note          VARCHAR(500)  NULL,
    pending_booking_id     BIGINT GENERATED ALWAYS AS
        (CASE WHEN status = 'PENDING' THEN booking_id END) STORED,
    CONSTRAINT pk_booking_adjustments PRIMARY KEY (id),
    CONSTRAINT uk_booking_adjustments_number UNIQUE (booking_id, proposal_number),
    CONSTRAINT uk_booking_adjustments_pending UNIQUE (pending_booking_id),
    CONSTRAINT fk_booking_adjustments_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_booking_adjustments_proposed_by FOREIGN KEY (proposed_by_id) REFERENCES users (id),
    CONSTRAINT fk_booking_adjustments_decided_by FOREIGN KEY (decided_by_id) REFERENCES users (id),
    CONSTRAINT ck_booking_adjustments_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'CANCELLED')),
    CONSTRAINT ck_booking_adjustments_amounts
        CHECK (labor_cost > 0 AND material_cost >= 0 AND total = labor_cost + material_cost
            AND previous_total = previous_labor_cost + previous_material_cost)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE booking_reschedules
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    booking_id         BIGINT       NOT NULL,
    status             VARCHAR(20)  NOT NULL,
    proposed_by_role   VARCHAR(20)  NOT NULL,
    proposed_by_id     BIGINT       NOT NULL,
    previous_date      DATE         NOT NULL,
    previous_time      TIME         NOT NULL,
    proposed_date      DATE         NOT NULL,
    proposed_time      TIME         NOT NULL,
    duration_minutes   INT          NOT NULL,
    reason             VARCHAR(500) NOT NULL,
    responded_by_id    BIGINT       NULL,
    responded_at       DATETIME(6)  NULL,
    response_note      VARCHAR(500) NULL,
    created_at         DATETIME(6)  NOT NULL,
    pending_booking_id BIGINT GENERATED ALWAYS AS
        (CASE WHEN status = 'PENDING' THEN booking_id END) STORED,
    CONSTRAINT pk_booking_reschedules PRIMARY KEY (id),
    CONSTRAINT uk_booking_reschedules_pending UNIQUE (pending_booking_id),
    CONSTRAINT fk_booking_reschedules_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_booking_reschedules_proposed_by FOREIGN KEY (proposed_by_id) REFERENCES users (id),
    CONSTRAINT fk_booking_reschedules_responded_by
        FOREIGN KEY (responded_by_id) REFERENCES users (id),
    CONSTRAINT ck_booking_reschedules_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'WITHDRAWN', 'CANCELLED')),
    CONSTRAINT ck_booking_reschedules_role CHECK (proposed_by_role IN ('CUSTOMER', 'WORKER')),
    INDEX idx_booking_reschedules_booking (booking_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE booking_completion_reports
(
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    booking_id        BIGINT        NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    work_summary      VARCHAR(2000) NOT NULL,
    notes             VARCHAR(1000) NULL,
    warranty_info     VARCHAR(500)  NULL,
    labor_cost        BIGINT        NOT NULL,
    material_cost     BIGINT        NOT NULL,
    total             BIGINT        NOT NULL,
    submitted_by_id   BIGINT        NOT NULL,
    submitted_at      DATETIME(6)   NOT NULL,
    reviewed_by_id    BIGINT        NULL,
    reviewed_at       DATETIME(6)   NULL,
    customer_feedback VARCHAR(1000) NULL,
    CONSTRAINT pk_booking_completion_reports PRIMARY KEY (id),
    CONSTRAINT fk_booking_completion_reports_booking
        FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_booking_completion_reports_submitted_by
        FOREIGN KEY (submitted_by_id) REFERENCES users (id),
    CONSTRAINT fk_booking_completion_reports_reviewed_by
        FOREIGN KEY (reviewed_by_id) REFERENCES users (id),
    CONSTRAINT ck_booking_completion_reports_status
        CHECK (status IN ('SUBMITTED', 'CONFIRMED', 'ISSUE_REPORTED', 'CLOSED')),
    CONSTRAINT ck_booking_completion_reports_amounts CHECK (total = labor_cost + material_cost),
    INDEX idx_booking_completion_reports_booking (booking_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE booking_completion_photos
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    report_id    BIGINT       NOT NULL,
    phase        VARCHAR(10)  NOT NULL,
    storage_key  VARCHAR(128) NOT NULL,
    content_type VARCHAR(50)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    CONSTRAINT pk_booking_completion_photos PRIMARY KEY (id),
    CONSTRAINT uk_booking_completion_photos_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_booking_completion_photos_report
        FOREIGN KEY (report_id) REFERENCES booking_completion_reports (id),
    CONSTRAINT ck_booking_completion_photos_phase CHECK (phase IN ('BEFORE', 'AFTER')),
    INDEX idx_booking_completion_photos_report (report_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
