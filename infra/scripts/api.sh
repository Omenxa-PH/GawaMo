#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
unset DEBUG TRACE
if grep -qx "APP_ENV=local" .env; then . infra/scripts/identity-env.sh; fi
exec java -jar apps/api/target/gawamo-api-0.1.0-SNAPSHOT.jar --spring.config.import='file:./.env[.properties]'
