-- Service requests published by customers.
--
-- service_requests             one row per request. Address and contact are a snapshot taken when the
--                              request is published or edited, so later address book changes do not
--                              affect it. Category, province/ward, schedule and status are kept as
--                              plain columns for future worker matching.
-- service_request_attachments  private photos/videos (local file storage, never public)
-- service_request_events       append-only activity history (created, updated, cancelled)
--
-- Statuses: OPEN and CANCELLED. Later workflows (quotations, bookings, ...) add statuses by
-- replacing ck_service_requests_status in a new migration. Requests are never deleted.

CREATE TABLE service_requests
(
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    customer_id         BIGINT        NOT NULL,
    client_request_id   VARCHAR(36)   NOT NULL,
    service_category_id BIGINT        NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    title               VARCHAR(120)  NOT NULL,
    description         VARCHAR(2000) NOT NULL,
    schedule_type       VARCHAR(20)   NOT NULL,
    preferred_date      DATE          NULL,
    preferred_time      TIME          NULL,
    estimated_budget    BIGINT        NULL,
    source_address_id   BIGINT        NULL,
    contact_name        VARCHAR(100)  NOT NULL,
    contact_phone       VARCHAR(20)   NOT NULL,
    province_code       VARCHAR(2)    NOT NULL,
    province_name       VARCHAR(100)  NOT NULL,
    ward_code           VARCHAR(5)    NOT NULL,
    ward_name           VARCHAR(100)  NOT NULL,
    street_address      VARCHAR(255)  NOT NULL,
    address_notes       VARCHAR(500)  NULL,
    cancellation_reason VARCHAR(500)  NULL,
    cancelled_at        DATETIME(6)   NULL,
    created_at          DATETIME(6)   NOT NULL,
    updated_at          DATETIME(6)   NOT NULL,
    CONSTRAINT pk_service_requests PRIMARY KEY (id),
    CONSTRAINT uk_service_requests_client_request UNIQUE (customer_id, client_request_id),
    CONSTRAINT fk_service_requests_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_service_requests_category
        FOREIGN KEY (service_category_id) REFERENCES service_categories (id),
    CONSTRAINT fk_service_requests_source_address
        FOREIGN KEY (source_address_id) REFERENCES customer_addresses (id) ON DELETE SET NULL,
    CONSTRAINT ck_service_requests_status CHECK (status IN ('OPEN', 'CANCELLED')),
    CONSTRAINT ck_service_requests_schedule_type
        CHECK (schedule_type IN ('ASAP', 'TODAY', 'SPECIFIC', 'FLEXIBLE')),
    CONSTRAINT ck_service_requests_budget
        CHECK (estimated_budget IS NULL OR estimated_budget > 0),
    INDEX idx_service_requests_customer_created (customer_id, created_at),
    INDEX idx_service_requests_matching (status, service_category_id, province_code, ward_code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE service_request_attachments
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    service_request_id BIGINT       NOT NULL,
    media_type         VARCHAR(10)  NOT NULL,
    storage_key        VARCHAR(128) NOT NULL,
    content_type       VARCHAR(50)  NOT NULL,
    original_filename  VARCHAR(255) NOT NULL,
    size_bytes         BIGINT       NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    CONSTRAINT pk_service_request_attachments PRIMARY KEY (id),
    CONSTRAINT uk_service_request_attachments_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_service_request_attachments_request
        FOREIGN KEY (service_request_id) REFERENCES service_requests (id),
    CONSTRAINT ck_service_request_attachments_media_type CHECK (media_type IN ('IMAGE', 'VIDEO')),
    INDEX idx_service_request_attachments_request (service_request_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE service_request_events
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    service_request_id BIGINT       NOT NULL,
    action             VARCHAR(20)  NOT NULL,
    from_status        VARCHAR(20)  NULL,
    to_status          VARCHAR(20)  NOT NULL,
    note               VARCHAR(500) NULL,
    actor_id           BIGINT       NULL,
    created_at         DATETIME(6)  NOT NULL,
    CONSTRAINT pk_service_request_events PRIMARY KEY (id),
    CONSTRAINT fk_service_request_events_request
        FOREIGN KEY (service_request_id) REFERENCES service_requests (id),
    CONSTRAINT fk_service_request_events_actor FOREIGN KEY (actor_id) REFERENCES users (id),
    INDEX idx_service_request_events_request (service_request_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
