-- Optional, deliberately coarse departure point. Never sourced from verification documents.
CREATE TABLE matching_origins (
    worker_id BIGINT PRIMARY KEY,
    latitude DECIMAL(4,2) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DECIMAL(5,2) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    FOREIGN KEY (worker_id) REFERENCES worker_profiles(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE matching_policies (
    version INT PRIMARY KEY,
    settings JSON NOT NULL,
    admin_id BIGINT,
    reason VARCHAR(500) NOT NULL,
    changed_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO matching_policies VALUES
(1,'{"skill":30,"distance":25,"reputation":20,"availability":15,"experience":10,"topN":5,"minimum":0,"radiusKm":30,"experienceJobs":20,"maxJobs":0}',NULL,'Cấu hình ban đầu',UTC_TIMESTAMP(6));

CREATE TABLE matching_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    policy_version INT NOT NULL,
    scope VARCHAR(16) NOT NULL,
    best_worker BIGINT,
    best_quote BIGINT,
    results JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    FOREIGN KEY (policy_version) REFERENCES matching_policies(version),
    INDEX idx_match_latest (scope,request_id,id)
) ENGINE=InnoDB;
