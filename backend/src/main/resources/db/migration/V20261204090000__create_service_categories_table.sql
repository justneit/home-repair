-- Service categories offered by workers. Managed by administrators; only active categories are
-- offered to new worker registrations. Categories are deactivated, never deleted, because
-- verification applications keep referencing them.
CREATE TABLE service_categories
(
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    name          VARCHAR(100)  NOT NULL,
    description   VARCHAR(500)  NULL,
    active        BOOLEAN       NOT NULL,
    display_order INT           NOT NULL,
    created_at    DATETIME(6)   NOT NULL,
    updated_at    DATETIME(6)   NOT NULL,
    CONSTRAINT pk_service_categories PRIMARY KEY (id),
    CONSTRAINT uk_service_categories_name UNIQUE (name),
    INDEX idx_service_categories_active_order (active, display_order)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

INSERT INTO service_categories (name, description, active, display_order, created_at, updated_at)
VALUES ('Điện dân dụng', 'Lắp đặt, sửa chữa hệ thống điện trong nhà', TRUE, 10, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
       ('Sửa chữa đường nước', 'Sửa rò rỉ, thông tắc, lắp đặt thiết bị vệ sinh', TRUE, 20, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
       ('Sửa chữa máy lạnh', 'Vệ sinh, nạp gas, sửa chữa máy lạnh', TRUE, 30, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
       ('Sửa chữa điện gia dụng', 'Sửa tủ lạnh, máy giặt, bình nóng lạnh và thiết bị gia dụng', TRUE, 40, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
       ('Sửa khóa', 'Mở khóa, thay và sửa chữa ổ khóa', TRUE, 50, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
       ('Sơn và sửa chữa nhà', 'Sơn tường, chống thấm, sửa chữa nhỏ', TRUE, 60, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
       ('Mộc và nội thất', 'Sửa chữa, lắp ráp đồ gỗ và nội thất', TRUE, 70, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
       ('Dịch vụ sửa chữa khác', 'Các dịch vụ sửa chữa nhà cửa khác', TRUE, 80, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));
