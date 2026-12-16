ALTER TABLE chat_messages ADD COLUMN quotation_id BIGINT NULL AFTER sender_id;

-- A legacy conversation can span multiple quotations from the same worker.
UPDATE chat_messages AS message
JOIN chat_conversations AS conversation ON conversation.id = message.conversation_id
JOIN quotations AS current_quotation ON current_quotation.id = conversation.quotation_id
SET message.quotation_id = COALESCE(
    (SELECT quotation.id
     FROM quotations AS quotation
     WHERE quotation.service_request_id = conversation.service_request_id
       AND quotation.worker_profile_id = current_quotation.worker_profile_id
       AND quotation.submitted_at <= message.created_at
     ORDER BY quotation.submitted_at DESC, quotation.id DESC
     LIMIT 1),
    conversation.quotation_id
);

ALTER TABLE chat_messages
    MODIFY COLUMN quotation_id BIGINT NOT NULL,
    DROP INDEX uk_chat_message_retry,
    ADD UNIQUE KEY uk_chat_message_retry (conversation_id, sender_id, quotation_id, client_id),
    ADD KEY idx_chat_round (quotation_id),
    ADD FOREIGN KEY (quotation_id) REFERENCES quotations(id),
    CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

ALTER TABLE chat_conversations DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE chat_dispute_resolutions CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE chat_dispute_access CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE in_app_notifications CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE chat_send_limits DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
