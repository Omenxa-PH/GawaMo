CREATE TABLE trust.reviews (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id uuid NOT NULL UNIQUE REFERENCES booking.bookings,
    customer_user_id uuid NOT NULL REFERENCES identity.users,
    provider_id uuid NOT NULL REFERENCES providers.profiles,
    rating smallint NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment text CHECK (length(comment) BETWEEN 1 AND 1000),
    visibility text NOT NULL DEFAULT 'VISIBLE' CHECK (visibility IN ('VISIBLE','HIDDEN')),
    moderation_reason text CHECK (length(moderation_reason) BETWEEN 1 AND 500),
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    CHECK (visibility <> 'HIDDEN' OR moderation_reason IS NOT NULL)
);

CREATE INDEX visible_provider_reviews ON trust.reviews(provider_id,created_at DESC,id DESC) WHERE visibility='VISIBLE';
CREATE INDEX reviews_visibility_order ON trust.reviews(visibility,created_at DESC,id DESC);
GRANT SELECT, INSERT ON trust.reviews TO gawamo_runtime;
GRANT UPDATE(visibility,moderation_reason,version) ON trust.reviews TO gawamo_runtime;