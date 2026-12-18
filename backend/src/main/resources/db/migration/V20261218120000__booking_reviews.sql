CREATE TABLE booking_reviews (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    booking_id BIGINT NOT NULL UNIQUE,
    rating TINYINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    feedback VARCHAR(1500) NOT NULL,
    tags VARCHAR(160) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    hidden BOOLEAN NOT NULL DEFAULT FALSE,
    response VARCHAR(1000),
    response_hidden BOOLEAN NOT NULL DEFAULT FALSE,
    revision INT NOT NULL DEFAULT 1,
    photo_version INT NOT NULL DEFAULT 1,
    FOREIGN KEY (booking_id) REFERENCES bookings(id),
    INDEX idx_reviews_date (created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Earlier versions are retained for the audit trail. Only the current set can be published.
CREATE TABLE review_photos (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    review_id BIGINT NOT NULL,
    photo_version INT NOT NULL,
    content MEDIUMBLOB NOT NULL,
    FOREIGN KEY (review_id) REFERENCES booking_reviews(id),
    INDEX idx_review_photos (review_id, photo_version)
) ENGINE=InnoDB;

CREATE TABLE review_events (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    review_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    action VARCHAR(24) NOT NULL,
    target VARCHAR(12) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    snapshot JSON NOT NULL,
    FOREIGN KEY (review_id) REFERENCES booking_reviews(id),
    FOREIGN KEY (actor_id) REFERENCES users(id),
    INDEX idx_review_events (review_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE review_reports (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    review_id BIGINT NOT NULL,
    reporter_id BIGINT NOT NULL,
    target VARCHAR(12) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    resolved_event BIGINT,
    active_target VARCHAR(12) GENERATED ALWAYS AS (IF(resolved_event IS NULL,target,NULL)) STORED,
    UNIQUE KEY uk_open_report (review_id, reporter_id, active_target),
    FOREIGN KEY (review_id) REFERENCES booking_reviews(id),
    FOREIGN KEY (reporter_id) REFERENCES users(id),
    FOREIGN KEY (resolved_event) REFERENCES review_events(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
