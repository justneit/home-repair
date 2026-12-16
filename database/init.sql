-- Home Repair: local database initialization.
-- Creates the empty application database only. All tables are managed by Flyway.
-- Run as a MySQL administrator, e.g.: mysql -u root -p < database/init.sql

CREATE DATABASE IF NOT EXISTS home_repair
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

-- Application user (run manually, replacing the password; do not commit real passwords):
--
-- CREATE USER IF NOT EXISTS 'home_repair_user'@'localhost' IDENTIFIED BY 'change_me';
-- GRANT ALL PRIVILEGES ON home_repair.* TO 'home_repair_user'@'localhost';
-- FLUSH PRIVILEGES;
