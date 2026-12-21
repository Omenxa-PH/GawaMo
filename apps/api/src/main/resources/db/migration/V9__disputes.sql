CREATE SCHEMA trust;
GRANT USAGE ON SCHEMA trust TO gawamo_runtime;
GRANT UPDATE(hold_flag) ON booking.bookings TO gawamo_runtime;

CREATE TABLE trust.disputes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id uuid NOT NULL REFERENCES booking.bookings,
    opened_by uuid NOT NULL REFERENCES identity.users,
    reason text NOT NULL CHECK (length(reason) BETWEEN 1 AND 500),
    details text NOT NULL CHECK (length(details) BETWEEN 1 AND 2000),
    status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_REVIEW','RESOLVED')),
    assignee_user_id uuid REFERENCES identity.users,
    resolution text CHECK (length(resolution) BETWEEN 1 AND 500),
    resolved_at timestamptz,
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    CHECK ((status = 'OPEN') = (assignee_user_id IS NULL)),
    CHECK ((status = 'RESOLVED') = (resolution IS NOT NULL AND resolved_at IS NOT NULL)),
    CHECK ((resolution IS NULL) = (resolved_at IS NULL))
);
CREATE UNIQUE INDEX one_active_dispute ON trust.disputes(booking_id) WHERE status <> 'RESOLVED';
CREATE INDEX disputes_booking_order ON trust.disputes(booking_id,created_at DESC,id DESC);
CREATE INDEX disputes_status_order ON trust.disputes(status,created_at DESC,id DESC);
GRANT SELECT, INSERT ON trust.disputes TO gawamo_runtime;
GRANT UPDATE(status,assignee_user_id,resolution,resolved_at,version) ON trust.disputes TO gawamo_runtime;