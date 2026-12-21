-- PostGIS requires administrator provisioning. Fail if bootstrap was skipped.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'postgis') THEN
        RAISE EXCEPTION 'PostGIS must be provisioned before migration';
    END IF;
END
$$;

CREATE EXTENSION btree_gist WITH SCHEMA extensions;
