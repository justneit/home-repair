ALTER TABLE service_requests
    DROP CHECK ck_service_requests_status,
    ADD CONSTRAINT ck_service_requests_status CHECK (status IN
        ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'AWAITING_PAYMENT', 'COMPLETED', 'WORKER_CANCELLED',
         'CANCELLED', 'TERMINATED', 'DISPUTED', 'EXPIRED'));

ALTER TABLE quotations
    DROP CHECK ck_quotations_closed_reason,
    ADD CONSTRAINT ck_quotations_closed_reason CHECK (closed_reason IS NULL OR closed_reason IN
        ('ANOTHER_ACCEPTED', 'REQUEST_CANCELLED', 'BOOKING_CANCELLED', 'CUSTOMER_REJECTED', 'EXPIRED', 'REQUEST_EXPIRED'));

ALTER TABLE bookings
    DROP CHECK ck_bookings_closure_reason,
    ADD CONSTRAINT ck_bookings_closure_reason CHECK (closure_reason IS NULL OR closure_reason IN
        ('CUSTOMER_CANCELLED', 'WORKER_CANCELLED', 'CUSTOMER_NO_SHOW', 'WORKER_NO_SHOW',
         'UNABLE_TO_REPAIR', 'ADJUSTMENT_REJECTED', 'CUSTOMER_DECLINED', 'DISPUTE', 'ADMIN_CANCELLED', 'INACTIVE'));

ALTER TABLE booking_reschedules
    DROP CHECK ck_booking_reschedules_status,
    ADD CONSTRAINT ck_booking_reschedules_status CHECK (status IN
        ('PENDING', 'ACCEPTED', 'REJECTED', 'WITHDRAWN', 'CANCELLED', 'EXPIRED'));
