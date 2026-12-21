#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
archive=$(mktemp)
trap 'rm -f "$archive"' EXIT

build_private_image() {
    expected=$(docker compose -f infra/compose/identity.yaml config --no-interpolate --images "$1")
    docker buildx build --platform linux/amd64 --provenance=false \
        --build-arg SOURCE_DATE_EPOCH=1797724800 \
        --output "type=docker,rewrite-timestamp=true,dest=$archive" \
        --tag "gawamo-$1:$2" - < "infra/compose/$3.Dockerfile"
    docker load --input "$archive"
    actual=$(docker image inspect --format '{{.Id}}' "gawamo-$1:$2")
    if [ "gawamo-$1@$actual" != "$expected" ]; then
        echo "Unexpected $1 build digest $actual, expected $expected." >&2
        exit 1
    fi
    docker image inspect --format 'Verified {{.Id}}' "$expected"
}

build_private_image scanner 1.5.5 Scanner
build_private_image objects 1.1.0 Objects
