CREATE SCHEMA catalog;
GRANT USAGE ON SCHEMA catalog TO gawamo_runtime;

-- Read-only module interfaces. No caller needs identity, evidence or address columns.
CREATE VIEW identity.active_provider_accounts AS
SELECT u.id FROM identity.users u
WHERE u.status='ACTIVE' AND EXISTS (
    SELECT FROM identity.user_roles r WHERE r.user_id=u.id AND r.role='PROVIDER'
);
CREATE VIEW providers.catalog_service_areas AS
SELECT sa.provider_id, sa.area_id
FROM providers.service_areas sa JOIN providers.areas a ON a.id=sa.area_id
WHERE a.active;

ALTER TABLE providers.profiles ADD COLUMN profile_image_consent boolean NOT NULL DEFAULT false;
ALTER TABLE providers.profiles ADD CHECK (NOT profile_image_consent OR profile_asset_id IS NOT NULL);
CREATE VIEW providers.catalog_profiles AS
SELECT p.id, p.public_name, p.slug, p.bio,
    CASE WHEN p.profile_image_consent THEN p.profile_asset_id END AS image_asset_id,
    ARRAY(SELECT sa.area_id FROM providers.catalog_service_areas sa WHERE sa.provider_id=p.id ORDER BY sa.area_id) AS area_ids
FROM providers.profiles p JOIN identity.active_provider_accounts u ON u.id=p.user_id
WHERE p.status='APPROVED'
  AND EXISTS (SELECT FROM providers.catalog_service_areas sa WHERE sa.provider_id=p.id)
  AND EXISTS (
    SELECT FROM providers.applications a
    JOIN providers.verification_documents d ON d.application_id=a.id
    WHERE a.provider_id=p.id AND a.status='APPROVED' AND d.review_status='ACCEPTED'
      AND d.expires_on >= (statement_timestamp() AT TIME ZONE 'Asia/Manila')::date
);
GRANT SELECT ON providers.catalog_profiles, providers.catalog_service_areas TO gawamo_runtime;

CREATE TABLE operations.image_derivatives (
    asset_id uuid PRIMARY KEY REFERENCES operations.assets,
    jpeg bytea NOT NULL CHECK (octet_length(jpeg) BETWEEN 1 AND 2097152)
);
GRANT SELECT, INSERT, DELETE ON operations.image_derivatives TO gawamo_runtime;

-- No active categories or synthetic providers are seeded.
CREATE TABLE catalog.categories (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    slug text NOT NULL UNIQUE CHECK (length(slug)<=80 AND slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    label text NOT NULL CHECK (length(btrim(label)) BETWEEN 1 AND 80),
    description text CHECK (length(btrim(description)) BETWEEN 1 AND 2000),
    credential_rule text CHECK (length(btrim(credential_rule)) BETWEEN 1 AND 500),
    active boolean NOT NULL,
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    version bigint NOT NULL DEFAULT 0 CHECK (version>=0)
);
CREATE INDEX categories_page ON catalog.categories(created_at DESC,id DESC);
CREATE INDEX categories_active_page ON catalog.categories(created_at DESC,id DESC) WHERE active;
CREATE TABLE catalog.offerings (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_id uuid NOT NULL REFERENCES providers.profiles,
    category_id uuid NOT NULL REFERENCES catalog.categories,
    title text NOT NULL CHECK (length(btrim(title)) BETWEEN 1 AND 100),
    description text NOT NULL CHECK (length(btrim(description)) BETWEEN 1 AND 2000),
    price_mode text NOT NULL CHECK (price_mode IN ('FIXED','QUOTE')),
    fixed_price_centavos bigint,
    duration_minutes integer CHECK (duration_minutes>0 AND duration_minutes%15=0),
    status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED','UNPUBLISHED')),
    image_asset_id uuid REFERENCES operations.assets,
    image_consent boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    version bigint NOT NULL DEFAULT 0 CHECK (version>=0),
    search_document tsvector GENERATED ALWAYS AS (
        to_tsvector('simple'::regconfig,title || ' ' || description)
    ) STORED,
    CHECK ((price_mode='FIXED' AND fixed_price_centavos IS NOT NULL AND
        fixed_price_centavos BETWEEN 1 AND 10000000 AND duration_minutes IS NOT NULL)
        OR (price_mode='QUOTE' AND fixed_price_centavos IS NULL)),
    CHECK (NOT image_consent OR image_asset_id IS NOT NULL)
);
CREATE INDEX offerings_owner_page ON catalog.offerings(provider_id,created_at DESC,id DESC);
CREATE INDEX offerings_category ON catalog.offerings(category_id);
CREATE INDEX offerings_image ON catalog.offerings(image_asset_id) WHERE image_asset_id IS NOT NULL;
CREATE INDEX offerings_public_page ON catalog.offerings(created_at DESC,id DESC) WHERE status='PUBLISHED';
CREATE INDEX offerings_public_category_page ON catalog.offerings(category_id,created_at DESC,id DESC) WHERE status='PUBLISHED';
CREATE INDEX offerings_public_price_page ON catalog.offerings(price_mode,created_at DESC,id DESC) WHERE status='PUBLISHED';
CREATE INDEX offerings_public_search ON catalog.offerings USING gin(search_document) WHERE status='PUBLISHED';
GRANT SELECT, INSERT, UPDATE ON catalog.categories TO gawamo_runtime;
GRANT SELECT, INSERT, UPDATE, DELETE ON catalog.offerings TO gawamo_runtime;
