-- Runs once as the image bootstrap administrator after PostGIS is installed.
\getenv runtime_password APP_DB_PASSWORD
\getenv migration_password APP_MIGRATION_PASSWORD
CREATE ROLE gawamo_runtime LOGIN PASSWORD :'runtime_password';
CREATE ROLE gawamo_migration LOGIN PASSWORD :'migration_password';

REVOKE ALL ON DATABASE gawamo FROM PUBLIC;
GRANT CONNECT ON DATABASE gawamo TO gawamo_runtime;
-- PostgreSQL requires database CREATE to install a trusted extension.
GRANT CONNECT, CREATE ON DATABASE gawamo TO gawamo_migration;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA foundation AUTHORIZATION gawamo_migration;
CREATE SCHEMA extensions AUTHORIZATION gawamo_migration;
GRANT USAGE ON SCHEMA extensions TO gawamo_runtime;
ALTER DATABASE gawamo SET search_path = public, extensions;
