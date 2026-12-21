CREATE SCHEMA booking;
GRANT USAGE ON SCHEMA booking TO gawamo_runtime;

-- Only the catalog owns this eligibility projection. Filter before paging leads.
CREATE VIEW catalog.quote_coverage AS
SELECT DISTINCT o.provider_id,o.category_id,sa.area_id
FROM catalog.offerings o
JOIN catalog.categories c ON c.id=o.category_id AND c.active AND c.credential_rule IS NULL
JOIN providers.catalog_profiles p ON p.id=o.provider_id
JOIN providers.catalog_service_areas sa ON sa.provider_id=p.id
WHERE o.status='PUBLISHED' AND o.price_mode='QUOTE';
GRANT SELECT ON catalog.quote_coverage TO gawamo_runtime;

CREATE TABLE booking.calendars (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_id uuid UNIQUE NOT NULL REFERENCES providers.profiles,
    version bigint NOT NULL DEFAULT 0 CHECK (version>=0),
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE booking.weekly_availability (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_id uuid NOT NULL REFERENCES booking.calendars(provider_id),
    day_of_week integer NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_local time NOT NULL, end_local time NOT NULL CHECK (end_local>start_local),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(provider_id,day_of_week,start_local)
);
CREATE TABLE booking.availability_overrides (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_id uuid NOT NULL REFERENCES booking.calendars(provider_id),
    local_date date NOT NULL, closed boolean NOT NULL,
    intervals_json jsonb NOT NULL CHECK (jsonb_typeof(intervals_json)='array' AND closed=(jsonb_array_length(intervals_json)=0)),
    created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(provider_id,local_date)
);
CREATE TABLE booking.job_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_user_id uuid NOT NULL REFERENCES identity.users,
    category_id uuid NOT NULL REFERENCES catalog.categories,
    area_id uuid NOT NULL REFERENCES providers.areas,
    address_snapshot_json jsonb NOT NULL,
    description text NOT NULL CHECK (length(btrim(description)) BETWEEN 1 AND 2000),
    window_start timestamptz NOT NULL, window_end timestamptz NOT NULL CHECK (window_end>window_start),
    status text NOT NULL CHECK (status IN ('OPEN','BOOKED','CLOSED','EXPIRED')),
    expires_at timestamptz NOT NULL CHECK (expires_at<=window_end),
    accepted_quote_id uuid, CHECK ((status='BOOKED')=(accepted_quote_id IS NOT NULL)),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX request_owner ON booking.job_requests(customer_user_id,created_at DESC,id DESC);
CREATE INDEX request_leads ON booking.job_requests(area_id,category_id,status,expires_at);
CREATE INDEX due_requests ON booking.job_requests(expires_at,id) WHERE status='OPEN';
CREATE TABLE booking.quotes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), request_id uuid NOT NULL REFERENCES booking.job_requests,
    provider_id uuid NOT NULL REFERENCES providers.profiles, offering_id uuid NOT NULL REFERENCES catalog.offerings,
    provider_name text NOT NULL, service_title_snapshot text NOT NULL,
    amount_centavos bigint NOT NULL CHECK (amount_centavos BETWEEN 1 AND 10000000),
    start_at timestamptz NOT NULL, end_at timestamptz NOT NULL CHECK (end_at>start_at),
    scope text NOT NULL CHECK (length(btrim(scope)) BETWEEN 1 AND 2000),
    status text NOT NULL CHECK (status IN ('SUBMITTED','ACCEPTED','WITHDRAWN','REJECTED','EXPIRED')),
    expires_at timestamptz NOT NULL CHECK (expires_at<=start_at),
    version bigint NOT NULL DEFAULT 0, UNIQUE(request_id,id), UNIQUE(request_id,id,provider_id),
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(), updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE booking.job_requests ADD FOREIGN KEY (id,accepted_quote_id) REFERENCES booking.quotes(request_id,id);
CREATE UNIQUE INDEX one_submission ON booking.quotes(request_id,provider_id) WHERE status='SUBMITTED';
CREATE UNIQUE INDEX one_acceptance ON booking.quotes(request_id) WHERE status='ACCEPTED';
CREATE INDEX quote_page ON booking.quotes(request_id,created_at DESC,id DESC);
CREATE INDEX due_quotes ON booking.quotes(expires_at,id) WHERE status='SUBMITTED';

CREATE TABLE booking.bookings (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_user_id uuid NOT NULL REFERENCES identity.users,
    provider_id uuid NOT NULL REFERENCES booking.calendars(provider_id),
    offering_id uuid REFERENCES catalog.offerings, request_id uuid UNIQUE REFERENCES booking.job_requests,
    quote_id uuid UNIQUE REFERENCES booking.quotes,
    FOREIGN KEY (request_id,quote_id,provider_id) REFERENCES booking.quotes(request_id,id,provider_id),
    category_id uuid NOT NULL REFERENCES catalog.categories,
    provider_name text NOT NULL, customer_display_name text NOT NULL,
    service_title_snapshot text NOT NULL, scope_snapshot text NOT NULL,
    price_centavos bigint NOT NULL CHECK (price_centavos BETWEEN 1 AND 10000000),
    currency text NOT NULL DEFAULT 'PHP' CHECK (currency='PHP'),
    area_id uuid NOT NULL REFERENCES providers.areas, address_snapshot_json jsonb NOT NULL,
    start_at timestamptz NOT NULL, end_at timestamptz NOT NULL CHECK (end_at>start_at),
    status text NOT NULL CHECK (status IN ('PENDING','CONFIRMED','DECLINED','EXPIRED','CANCELLED')),
    expires_at timestamptz CHECK (expires_at<=start_at),
    note text CHECK (length(note) BETWEEN 1 AND 2000), hold_flag boolean NOT NULL DEFAULT false,
    initiated_via text NOT NULL,
    CHECK ((initiated_via='DIRECT' AND offering_id IS NOT NULL AND request_id IS NULL AND quote_id IS NULL)
        OR (initiated_via='QUOTE' AND offering_id IS NULL AND request_id IS NOT NULL AND quote_id IS NOT NULL
            AND status IN ('CONFIRMED','CANCELLED'))),
    CHECK ((status='PENDING')=(expires_at IS NOT NULL)),
    version bigint NOT NULL DEFAULT 0, UNIQUE(id,provider_id,start_at,end_at),
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX customer_bookings ON booking.bookings(customer_user_id,created_at DESC,id DESC);
CREATE INDEX provider_bookings ON booking.bookings(provider_id,status,start_at);
CREATE INDEX provider_booking_page ON booking.bookings(provider_id,created_at DESC,id DESC);
CREATE INDEX due_bookings ON booking.bookings(expires_at,id) WHERE status='PENDING';
CREATE TABLE booking.reservations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), booking_id uuid NOT NULL UNIQUE,
    provider_id uuid NOT NULL, start_at timestamptz NOT NULL, end_at timestamptz NOT NULL CHECK (end_at>start_at),
    active boolean NOT NULL DEFAULT true, created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(booking_id,provider_id,start_at,end_at) REFERENCES booking.bookings(id,provider_id,start_at,end_at),
    CONSTRAINT active_nonoverlap EXCLUDE USING gist (
        provider_id WITH =, tstzrange(start_at,end_at,'[)') WITH &&
    ) WHERE (active)
);

CREATE TABLE booking.booking_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), booking_id uuid NOT NULL REFERENCES booking.bookings,
    from_status text, to_status text NOT NULL, actor_user_id uuid REFERENCES identity.users,
    reason text CHECK (length(reason)<=500), occurred_at timestamptz NOT NULL,
    version bigint NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(booking_id,version)
);
CREATE TABLE booking.request_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), request_id uuid NOT NULL REFERENCES booking.job_requests,
    from_status text, to_status text NOT NULL, actor_user_id uuid REFERENCES identity.users,
    reason text CHECK (length(reason)<=500), occurred_at timestamptz NOT NULL,
    version bigint NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(request_id,version)
);
CREATE TABLE booking.quote_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), quote_id uuid NOT NULL REFERENCES booking.quotes,
    from_status text, to_status text NOT NULL, actor_user_id uuid REFERENCES identity.users,
    occurred_at timestamptz NOT NULL, version bigint NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(quote_id,version)
);
GRANT SELECT,INSERT ON ALL TABLES IN SCHEMA booking TO gawamo_runtime;
GRANT UPDATE(version,updated_at) ON booking.calendars TO gawamo_runtime;
GRANT DELETE ON booking.weekly_availability,booking.availability_overrides TO gawamo_runtime;
GRANT UPDATE(status,version,updated_at,accepted_quote_id) ON booking.job_requests TO gawamo_runtime;
GRANT UPDATE(status,version,updated_at) ON booking.quotes TO gawamo_runtime;
GRANT UPDATE(status,version,updated_at,expires_at) ON booking.bookings TO gawamo_runtime;
GRANT UPDATE(active) ON booking.reservations TO gawamo_runtime;

ALTER TABLE messaging.outbox ADD CONSTRAINT booking_event_ids CHECK (
    CASE
      WHEN event_type IN ('BookingRequested','BookingConfirmed','BookingCancelled','BookingDeclined','BookingExpired')
        THEN payload_json=jsonb_build_object('bookingId',aggregate_id)
      WHEN event_type IN ('JobRequestOpened','JobRequestClosed','JobRequestExpired')
        THEN payload_json=jsonb_build_object('requestId',aggregate_id)
      WHEN event_type IN ('QuoteSubmitted','QuoteWithdrawn','QuoteExpired','QuoteRejected','QuoteAccepted')
        THEN payload_json=jsonb_build_object('quoteId',aggregate_id)
      ELSE true
    END
);
