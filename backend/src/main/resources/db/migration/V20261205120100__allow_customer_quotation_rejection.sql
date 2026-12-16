ALTER TABLE quotations
    DROP CHECK ck_quotations_closed_reason,
    ADD CONSTRAINT ck_quotations_closed_reason CHECK (closed_reason IS NULL OR closed_reason IN
        ('ANOTHER_ACCEPTED', 'REQUEST_CANCELLED', 'BOOKING_CANCELLED', 'CUSTOMER_REJECTED'));
