ALTER TABLE bookings
    ADD COLUMN check_in_at DATETIME(6) NULL,
    ADD COLUMN arrival_code VARCHAR(6) NULL,
    ADD COLUMN code_expires_at DATETIME(6) NULL,
    ADD COLUMN code_failures INT NOT NULL DEFAULT 0;

ALTER TABLE booking_adjustments
    ADD COLUMN evidence_key VARCHAR(255) NULL,
    ADD COLUMN evidence_type VARCHAR(64) NULL;
