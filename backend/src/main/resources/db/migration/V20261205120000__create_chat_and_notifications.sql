CREATE TABLE chat_conversations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    service_request_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    worker_id BIGINT NOT NULL,
    quotation_id BIGINT NOT NULL,
    customer_read_id BIGINT NOT NULL DEFAULT 0,
    worker_read_id BIGINT NOT NULL DEFAULT 0,
    activity_at DATETIME(6) NOT NULL,
    purged_at DATETIME(6),
    UNIQUE KEY uk_chat_participants (service_request_id, customer_id, worker_id),
    KEY idx_chat_customer (customer_id, activity_at),
    KEY idx_chat_worker (worker_id, activity_at),
    FOREIGN KEY (service_request_id) REFERENCES service_requests(id),
    FOREIGN KEY (customer_id) REFERENCES users(id),
    FOREIGN KEY (worker_id) REFERENCES users(id),
    FOREIGN KEY (quotation_id) REFERENCES quotations(id)
);

CREATE TABLE chat_messages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    client_id CHAR(36) NOT NULL,
    body VARCHAR(2000),
    storage_key VARCHAR(128),
    content_type VARCHAR(50),
    created_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_chat_message_retry (conversation_id, sender_id, client_id),
    UNIQUE KEY uk_chat_image (storage_key),
    KEY idx_chat_history (conversation_id, id),
    KEY idx_chat_sender_time (sender_id, created_at),
    FOREIGN KEY (conversation_id) REFERENCES chat_conversations(id) ON DELETE CASCADE,
    FOREIGN KEY (sender_id) REFERENCES users(id),
    CHECK (body IS NOT NULL OR storage_key IS NOT NULL)
);

CREATE TABLE chat_dispute_resolutions (
    booking_id BIGINT NOT NULL PRIMARY KEY,
    admin_id BIGINT NOT NULL,
    resolved_at DATETIME(6) NOT NULL,
    resolution VARCHAR(500) NOT NULL,
    FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE CASCADE,
    FOREIGN KEY (admin_id) REFERENCES users(id)
);

CREATE TABLE chat_dispute_access (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    admin_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    operation VARCHAR(20) NOT NULL,
    accessed_at DATETIME(6) NOT NULL,
    FOREIGN KEY (conversation_id) REFERENCES chat_conversations(id) ON DELETE CASCADE,
    FOREIGN KEY (admin_id) REFERENCES users(id),
    FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE CASCADE
);

CREATE TABLE in_app_notifications (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    recipient_id BIGINT NOT NULL,
    event_key VARCHAR(110) NOT NULL,
    title VARCHAR(150) NOT NULL,
    destination VARCHAR(180) NOT NULL,
    fallback_destination VARCHAR(180),
    conversation_id BIGINT,
    created_at DATETIME(6) NOT NULL,
    read_at DATETIME(6),
    UNIQUE KEY uk_notification_event (recipient_id, event_key),
    KEY idx_notification_recipient (recipient_id, id),
    KEY idx_notification_unread (recipient_id, read_at),
    FOREIGN KEY (recipient_id) REFERENCES users(id)
);

INSERT INTO chat_conversations
    (service_request_id, customer_id, worker_id, quotation_id, activity_at)
SELECT q.service_request_id, r.customer_id, w.user_id, q.id, q.updated_at
FROM quotations q
JOIN service_requests r ON r.id = q.service_request_id
JOIN worker_profiles w ON w.id = q.worker_profile_id
WHERE q.id = (SELECT MAX(latest.id) FROM quotations latest
              WHERE latest.service_request_id = q.service_request_id
                AND latest.worker_profile_id = q.worker_profile_id);

CREATE TABLE chat_send_limits (
    user_id BIGINT NOT NULL PRIMARY KEY
);
