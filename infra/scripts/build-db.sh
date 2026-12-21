#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
expected=$(docker compose config --no-interpolate --images db)
archive=$(mktemp)
trap 'rm -f "$archive"' EXIT

# Export first because BuildKit cannot rewrite timestamps while unpacking.
# Only the Dockerfile is sent, never local settings or database credentials.
docker buildx build --platform linux/amd64 --provenance=false \
    --build-arg SOURCE_DATE_EPOCH=1797724800 \
    --output "type=docker,rewrite-timestamp=true,dest=$archive" \
    --tag gawamo-postgis:18.7-3.7.0 - < infra/compose/Dockerfile
docker load --input "$archive"
actual=$(docker image inspect --format '{{.Id}}' gawamo-postgis:18.7-3.7.0)
if [ "gawamo-postgis@$actual" != "$expected" ]; then
    echo "Expected $expected, got gawamo-postgis@$actual." >&2
    docker image inspect --format 'Built layers: {{json .RootFS.Layers}}' "$actual" >&2
    exit 1
fi
docker image inspect --format 'Verified {{.Id}}' "$expected"
