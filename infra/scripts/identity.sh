#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
. infra/scripts/identity-env.sh
case "${1:-}" in
    up) exec docker compose -f infra/compose/identity.yaml up -d ;;
    stop) exec docker compose -f infra/compose/identity.yaml stop ;;
    enroll|recover) exec java -Dloader.main=com.omnexa.gawamo.identity.internal.AdminEnrollment \
        -cp apps/api/target/gawamo-api-0.1.0-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher "$1" ;;
    *) echo 'Usage: identity.sh up|stop|enroll|recover' >&2; exit 1 ;;
esac
