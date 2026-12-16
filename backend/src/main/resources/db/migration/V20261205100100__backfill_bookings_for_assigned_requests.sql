-- Creates the missing booking for every request that was ASSIGNED (quotation accepted) before the
-- booking module existed. Nothing is changed or deleted: schedule and prices come from the accepted
-- quotation, address and contact from the request snapshot. Idempotent (NOT EXISTS guards).
--
-- Vietnam has no daylight saving time, so UTC = local time - 7 hours.

INSERT INTO bookings (service_request_id, quotation_id, worker_profile_id, customer_id, status,
                      appointment_date, appointment_time, duration_minutes, starts_at, ends_at,
                      labor_cost, material_cost, inspection_fee, agreed_total, price_version,
                      commission_rate_bps, source_address_id, contact_name, contact_phone,
                      province_code, province_name, ward_code, ward_name, street_address,
                      address_notes, payment_status, confirmed_at, updated_at)
SELECT r.id,
       q.id,
       q.worker_profile_id,
       r.customer_id,
       'CONFIRMED',
       q.appointment_date,
       q.appointment_time,
       q.duration_minutes,
       TIMESTAMP(q.appointment_date, q.appointment_time) - INTERVAL 7 HOUR,
       TIMESTAMP(q.appointment_date, q.appointment_time) - INTERVAL 7 HOUR
           + INTERVAL q.duration_minutes MINUTE,
       q.labor_cost,
       q.material_cost,
       q.inspection_fee,
       q.estimated_total,
       1,
       q.commission_rate_bps,
       r.source_address_id,
       r.contact_name,
       r.contact_phone,
       r.province_code,
       r.province_name,
       r.ward_code,
       r.ward_name,
       r.street_address,
       r.address_notes,
       'NOT_DUE',
       COALESCE(r.assigned_at, q.accepted_at, q.updated_at),
       COALESCE(r.assigned_at, q.accepted_at, q.updated_at)
FROM service_requests r
         JOIN quotations q ON q.id = r.accepted_quotation_id
WHERE r.status = 'ASSIGNED'
  AND q.status = 'ACCEPTED'
  AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.quotation_id = q.id)
  AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.active_request_id = r.id);

INSERT INTO booking_events (booking_id, action, from_status, to_status, note, actor_id, actor_role,
                            created_at)
SELECT b.id, 'CREATED', NULL, 'CONFIRMED', 'Tạo từ báo giá đã chấp nhận trước đây.', NULL, 'SYSTEM',
       b.confirmed_at
FROM bookings b
WHERE NOT EXISTS (SELECT 1 FROM booking_events e WHERE e.booking_id = b.id);
