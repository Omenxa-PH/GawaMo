CREATE SCHEMA identity;
CREATE SCHEMA providers;
CREATE SCHEMA operations;
CREATE SCHEMA messaging;
GRANT USAGE ON SCHEMA identity, providers, operations, messaging TO gawamo_runtime;

CREATE TABLE identity.users (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email_normalized text NOT NULL UNIQUE CHECK (email_normalized = lower(btrim(email_normalized))),
    password_hash text NOT NULL,
    display_name text NOT NULL CHECK (length(display_name) BETWEEN 1 AND 80),
    status text NOT NULL CHECK (status IN ('UNVERIFIED','ACTIVE','DISABLED')),
    email_verified_at timestamptz, terms_version text NOT NULL, privacy_notice_version text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CHECK (status <> 'ACTIVE' OR email_verified_at IS NOT NULL)
);
CREATE INDEX users_status ON identity.users(status);
CREATE TABLE identity.user_roles (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES identity.users,
    role text NOT NULL CHECK (role IN ('CUSTOMER','PROVIDER','ADMIN_VERIFIER','ADMIN_OPS','ADMIN_SUPPORT','ADMIN_AUDITOR')),
    created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(user_id,role)
);
CREATE TABLE identity.sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid REFERENCES identity.users,
    token_hash bytea NOT NULL UNIQUE, csrf_token_hash bytea NOT NULL,
    expires_at timestamptz NOT NULL, last_seen_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz, mfa_verified_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0
);
CREATE INDEX sessions_user ON identity.sessions(user_id) WHERE revoked_at IS NULL;
CREATE INDEX sessions_expiry ON identity.sessions(expires_at);
CREATE TABLE identity.one_time_tokens (
    id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES identity.users,
    purpose text NOT NULL CHECK (purpose IN ('VERIFY_EMAIL','RESET_PASSWORD')),
    token_hash bytea NOT NULL UNIQUE, expires_at timestamptz NOT NULL, consumed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX tokens_expiry ON identity.one_time_tokens(purpose,expires_at);
CREATE UNIQUE INDEX one_outstanding ON identity.one_time_tokens(user_id,purpose) WHERE consumed_at IS NULL;
CREATE TABLE identity.mail_delivery (
    id uuid PRIMARY KEY REFERENCES identity.one_time_tokens, ciphertext bytea NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE identity.admin_factors (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid UNIQUE NOT NULL REFERENCES identity.users,
    ciphertext bytea NOT NULL, last_step bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0
);
CREATE TABLE identity.mfa_challenges (
    id uuid PRIMARY KEY, session_id uuid NOT NULL REFERENCES identity.sessions,
    expires_at timestamptz NOT NULL, consumed_at timestamptz, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX pending_challenge ON identity.mfa_challenges(session_id) WHERE consumed_at IS NULL;
CREATE TABLE identity.rate_limits (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), bucket bytea NOT NULL UNIQUE, hits integer NOT NULL,
    expires_at timestamptz NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX limits_expiry ON identity.rate_limits(expires_at);

CREATE TABLE providers.areas (
    id uuid PRIMARY KEY, slug text NOT NULL UNIQUE, label text NOT NULL,
    municipality text NOT NULL, province text NOT NULL, active boolean NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0
);
INSERT INTO providers.areas(id,slug,label,municipality,province,active)
VALUES ('9df84037-c0da-47f2-b369-f1280eaa142e','cabuyao-laguna','Cabuyao','Cabuyao','Laguna',true);

CREATE TABLE identity.addresses (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES identity.users,
    area_id uuid NOT NULL REFERENCES providers.areas, label text NOT NULL, line1 text NOT NULL,
    line2 text, postal_code text, latitude numeric, longitude numeric,
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CHECK ((latitude IS NULL) = (longitude IS NULL) AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
);
CREATE INDEX address_owner ON identity.addresses(user_id,created_at,id);
CREATE TABLE identity.privacy_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES identity.users,
    kind text NOT NULL CHECK (kind IN ('ACCESS','CORRECTION','DELETION','DEACTIVATION')),
    description text, status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_REVIEW','RESOLVED')),
    resolved_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(), version bigint NOT NULL DEFAULT 0
);
CREATE INDEX privacy_owner ON identity.privacy_requests(user_id,created_at,id);
CREATE INDEX privacy_queue ON identity.privacy_requests(status,created_at);

CREATE TABLE operations.assets (
    id uuid PRIMARY KEY, owner_user_id uuid NOT NULL REFERENCES identity.users,
    storage_key text NOT NULL UNIQUE, media_type text NOT NULL CHECK (media_type IN ('image/png','image/jpeg','application/pdf')),
    byte_size bigint NOT NULL CHECK (byte_size BETWEEN 1 AND 10485760),
    purpose text NOT NULL CHECK (purpose IN ('VERIFICATION','PROFILE','OFFERING','DISPUTE')),
    scan_status text NOT NULL DEFAULT 'PENDING' CHECK (scan_status IN ('PENDING','CLEAN','REJECTED')),
    visibility text NOT NULL DEFAULT 'PRIVATE' CHECK (visibility IN ('PRIVATE','PUBLIC_DERIVATIVE')),
    checksum bytea NOT NULL, deleted_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(), version bigint NOT NULL DEFAULT 0,
    CHECK (media_type <> 'application/pdf' OR purpose='VERIFICATION'),
    CHECK (visibility='PRIVATE' OR (purpose IN ('PROFILE','OFFERING') AND scan_status='CLEAN'))
);
CREATE INDEX asset_owner ON operations.assets(owner_user_id) WHERE deleted_at IS NULL;
CREATE TABLE providers.profiles (
    id uuid PRIMARY KEY, user_id uuid NOT NULL UNIQUE REFERENCES identity.users,
    public_name text NOT NULL, slug text NOT NULL UNIQUE, bio text NOT NULL,
    status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PENDING','APPROVED','REJECTED','SUSPENDED')),
    approved_at timestamptz, profile_asset_id uuid REFERENCES operations.assets,
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0
);
CREATE INDEX profile_status ON providers.profiles(status,created_at,id);
CREATE TABLE providers.service_areas (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), provider_id uuid NOT NULL REFERENCES providers.profiles,
    area_id uuid NOT NULL REFERENCES providers.areas, created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(provider_id,area_id)
);
CREATE INDEX areas_provider ON providers.service_areas(area_id,provider_id);
CREATE TABLE providers.applications (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), provider_id uuid NOT NULL REFERENCES providers.profiles,
    status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED')),
    submitted_at timestamptz, reviewer_user_id uuid REFERENCES identity.users, reason text, decided_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CHECK ((status='DRAFT') = (submitted_at IS NULL)),
    CHECK (status NOT IN ('APPROVED','REJECTED') OR
           (reviewer_user_id IS NOT NULL AND decided_at IS NOT NULL AND reason IS NOT NULL AND length(trim(reason)) BETWEEN 1 AND 500))
);
CREATE UNIQUE INDEX active_application ON providers.applications(provider_id) WHERE status IN ('DRAFT','SUBMITTED');
CREATE INDEX application_queue ON providers.applications(status,created_at,id);
CREATE TABLE providers.verification_documents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), application_id uuid NOT NULL REFERENCES providers.applications,
    document_type text NOT NULL CHECK (document_type='SYNTHETIC_ID'), asset_id uuid NOT NULL REFERENCES operations.assets,
    expires_on date NOT NULL, review_status text NOT NULL DEFAULT 'PENDING' CHECK (review_status IN ('PENDING','ACCEPTED','REJECTED')),
    created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(application_id,asset_id)
);
CREATE INDEX document_asset ON providers.verification_documents(asset_id);
CREATE FUNCTION providers.guard_review() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME='applications' THEN
        IF OLD.status IN ('APPROVED','REJECTED') THEN RAISE EXCEPTION 'immutable decision'; END IF;
    ELSE
        IF EXISTS (SELECT FROM providers.applications WHERE id=OLD.application_id AND
                   (status IN ('APPROVED','REJECTED') OR (TG_OP='DELETE' AND status<>'DRAFT')))
        THEN RAISE EXCEPTION 'immutable evidence'; END IF;
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER preserve_decisions BEFORE UPDATE OR DELETE ON providers.applications
    FOR EACH ROW EXECUTE FUNCTION providers.guard_review();
CREATE TRIGGER preserve_evidence BEFORE UPDATE OR DELETE ON providers.verification_documents
    FOR EACH ROW EXECUTE FUNCTION providers.guard_review();

CREATE TABLE operations.audit_log (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), actor_user_id uuid REFERENCES identity.users,
    action text NOT NULL, target_type text NOT NULL, target_id uuid NOT NULL, reason text,
    request_id uuid NOT NULL, metadata_redacted jsonb NOT NULL DEFAULT '{}',
    occurred_at timestamptz NOT NULL DEFAULT now(), created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_target ON operations.audit_log(target_type,target_id,occurred_at);
CREATE TABLE operations.idempotency_keys (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), actor_user_id uuid NOT NULL REFERENCES identity.users,
    route_scope text NOT NULL, key_hash bytea NOT NULL, request_hash bytea NOT NULL,
    response_code int, response_reference uuid, expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(actor_user_id,route_scope,key_hash)
);
CREATE INDEX key_expiry ON operations.idempotency_keys(expires_at);
CREATE TABLE messaging.outbox (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(), event_id uuid NOT NULL UNIQUE, event_type text NOT NULL,
    aggregate_id uuid NOT NULL, payload_json jsonb NOT NULL, attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(), lease_until timestamptz,
    status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','PROCESSING','SENT','DEAD')),
    last_error_code text, created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(), version bigint NOT NULL DEFAULT 0,
    CHECK (event_type NOT IN ('VERIFY_EMAIL','RESET_PASSWORD') OR payload_json = jsonb_build_object('tokenId',aggregate_id))
);
CREATE INDEX pending_events ON messaging.outbox(next_attempt_at,id) WHERE status IN ('PENDING','PROCESSING');

GRANT SELECT ON providers.areas TO gawamo_runtime;
GRANT SELECT,INSERT,UPDATE ON identity.users,identity.sessions,identity.one_time_tokens,identity.mfa_challenges,
    providers.profiles,providers.applications,operations.assets,operations.idempotency_keys,messaging.outbox TO gawamo_runtime;
GRANT SELECT,INSERT,DELETE ON identity.mail_delivery,providers.service_areas TO gawamo_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON identity.addresses,identity.rate_limits TO gawamo_runtime;
GRANT SELECT,INSERT ON identity.privacy_requests TO gawamo_runtime;
GRANT SELECT,INSERT,DELETE,UPDATE(review_status) ON providers.verification_documents TO gawamo_runtime;
GRANT SELECT,UPDATE(last_step,updated_at,version) ON identity.admin_factors TO gawamo_runtime;
GRANT SELECT,INSERT ON identity.user_roles TO gawamo_runtime;
ALTER TABLE identity.user_roles ENABLE ROW LEVEL SECURITY;
CREATE POLICY read_roles ON identity.user_roles FOR SELECT TO gawamo_runtime USING (true);
CREATE POLICY non_admin_roles ON identity.user_roles FOR INSERT TO gawamo_runtime WITH CHECK (role IN ('CUSTOMER','PROVIDER'));
GRANT INSERT ON operations.audit_log TO gawamo_runtime;
