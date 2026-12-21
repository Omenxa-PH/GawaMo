ALTER TABLE booking.bookings
    DROP CONSTRAINT bookings_status_check,
    DROP CONSTRAINT bookings_check2,
    ADD CONSTRAINT bookings_status_check CHECK (status IN (
        'PENDING','CONFIRMED','DECLINED','EXPIRED','CANCELLED',
        'IN_PROGRESS','COMPLETION_REQUESTED','COMPLETED'
    )),
    ADD CONSTRAINT bookings_source_check CHECK (
        (initiated_via='DIRECT' AND offering_id IS NOT NULL AND request_id IS NULL AND quote_id IS NULL)
        OR (initiated_via='QUOTE' AND offering_id IS NULL AND request_id IS NOT NULL AND quote_id IS NOT NULL
            AND status IN ('CONFIRMED','CANCELLED','IN_PROGRESS','COMPLETION_REQUESTED','COMPLETED'))
    );