#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
for service in scanner objects; do
    image=$(docker compose -f infra/compose/identity.yaml config --no-interpolate --images "$service")
    trivy image --disable-telemetry --scanners vuln --image-src docker --platform linux/amd64 \
        --no-progress --severity HIGH,CRITICAL --exit-code 1 "$image"
done
