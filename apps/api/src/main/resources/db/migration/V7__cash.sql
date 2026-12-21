CREATE SCHEMA payments;
GRANT USAGE ON SCHEMA payments TO gawamo_runtime;

CREATE TABLE payments.cash_records (
    booking_id uuid PRIMARY KEY REFERENCES booking.bookings,
    expected_centavos bigint NOT NULL CHECK (expected_centavos BETWEEN 1 AND 10000000),
    currency text NOT NULL CHECK (currency = 'PHP'),
    status text NOT NULL CHECK (status IN ('CASH_DUE','CASH_REPORTED','CASH_CONFIRMED','CASH_DISPUTED','CASH_VOID')),
    reported_centavos bigint CHECK (reported_centavos = expected_centavos),
    reported_by uuid REFERENCES identity.users,
    reported_at timestamptz,
    confirmed_by uuid REFERENCES identity.users,
    confirmed_at timestamptz,
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    CHECK ((status IN ('CASH_REPORTED','CASH_CONFIRMED','CASH_DISPUTED')) = (reported_centavos IS NOT NULL)),
    CHECK ((reported_centavos IS NULL) = (reported_by IS NULL) AND (reported_by IS NULL) = (reported_at IS NULL)),
    CHECK ((confirmed_by IS NULL) = (confirmed_at IS NULL)),
    CHECK (status <> 'CASH_CONFIRMED' OR confirmed_at IS NOT NULL),
    CHECK (confirmed_at IS NULL OR status IN ('CASH_CONFIRMED','CASH_DISPUTED'))
);

CREATE TABLE payments.cash_history (
    booking_id uuid NOT NULL REFERENCES payments.cash_records,
    version bigint NOT NULL,
    status text NOT NULL CHECK (status IN ('CASH_DUE','CASH_REPORTED','CASH_CONFIRMED','CASH_DISPUTED','CASH_VOID')),
    actor_user_id uuid REFERENCES identity.users,
    occurred_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    PRIMARY KEY (booking_id,version)
);

ALTER TABLE messaging.outbox ADD COLUMN cash_applied_at timestamptz;
ALTER TABLE messaging.outbox ADD COLUMN cash_retry_at timestamptz;
CREATE INDEX cash_events_due ON messaging.outbox (coalesce(cash_retry_at,created_at),id)
    WHERE cash_applied_at IS NULL AND event_type IN ('BookingConfirmed','BookingCancelled');

GRANT SELECT, INSERT ON payments.cash_records, payments.cash_history TO gawamo_runtime;
GRANT UPDATE(status,reported_centavos,reported_by,reported_at,confirmed_by,confirmed_at,version)
    ON payments.cash_records TO gawamo_runtime;
GRANT UPDATE(cash_applied_at,cash_retry_at) ON messaging.outbox TO gawamo_runtime;