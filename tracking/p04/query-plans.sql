-- Run only on an isolated local database containing the synthetic catalog fixtures.
-- Requires the synthetic-cleaning category and the Synthetic Cabuyao Cleaning provider from the browser check.
-- Execute with psql -X -v ON_ERROR_STOP=1. Extra offerings roll back.
BEGIN;
SELECT id AS provider_id FROM providers.catalog_profiles WHERE public_name='Synthetic Cabuyao Cleaning' LIMIT 1 \gset
SELECT id AS category_id FROM catalog.categories WHERE slug='synthetic-cleaning' AND active \gset

INSERT INTO catalog.offerings(provider_id,category_id,title,description,price_mode,fixed_price_centavos,
                              duration_minutes,status,created_at)
SELECT :'provider_id',:'category_id',
       CASE WHEN i % 5000 = 0 THEN 'Rarefixture cleaning' ELSE 'Synthetic cleaning fixture' END,
       'Synthetic text for the query-plan check',CASE WHEN i%3=0 THEN 'QUOTE' ELSE 'FIXED' END,
       CASE WHEN i%3=0 THEN NULL ELSE 125000 END,45,
       CASE WHEN i%11=0 THEN 'DRAFT' ELSE 'PUBLISHED' END,
       statement_timestamp()-i*interval '1 second'
FROM generate_series(1,30000) i;
ANALYZE catalog.offerings;
SET LOCAL ROLE gawamo_runtime;
\echo Keyset page with area, category and price mode
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, SUMMARY OFF, TIMING OFF)
SELECT * FROM (
    SELECT o.*,p.public_name,p.image_asset_id AS profile_image_asset_id,p.area_ids
    FROM catalog.offerings o
    JOIN LATERAL (SELECT p.* FROM providers.catalog_profiles p WHERE p.id=o.provider_id OFFSET 0) p ON true
    WHERE o.status='PUBLISHED' AND true
      AND EXISTS (SELECT FROM catalog.categories c WHERE c.id=o.category_id
          AND c.active AND c.credential_rule IS NULL OFFSET 0)
      AND EXISTS (SELECT FROM providers.catalog_service_areas sa
          WHERE sa.provider_id=o.provider_id AND sa.area_id='9df84037-c0da-47f2-b369-f1280eaa142e' OFFSET 0)
      AND o.category_id=:'category_id' AND o.price_mode='FIXED'
) scoped WHERE (created_at,id)<(statement_timestamp()-interval '300 seconds','ffffffff-ffff-ffff-ffff-ffffffffffff')
ORDER BY created_at DESC,id DESC LIMIT 21;
\echo Text search with published visibility
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, SUMMARY OFF, TIMING OFF)
SELECT * FROM (
    SELECT o.*,p.public_name,p.image_asset_id AS profile_image_asset_id,p.area_ids
    FROM catalog.offerings o
    JOIN LATERAL (SELECT p.* FROM providers.catalog_profiles p WHERE p.id=o.provider_id OFFSET 0) p ON true
    WHERE o.status='PUBLISHED' AND true
      AND EXISTS (SELECT FROM catalog.categories c WHERE c.id=o.category_id
          AND c.active AND c.credential_rule IS NULL OFFSET 0)
      AND o.search_document @@ plainto_tsquery('simple'::regconfig,'rarefixture')
) scoped ORDER BY created_at DESC,id DESC LIMIT 21;
ROLLBACK;
SELECT count(*) AS remaining_scale_fixtures FROM catalog.offerings WHERE description='Synthetic text for the query-plan check';
