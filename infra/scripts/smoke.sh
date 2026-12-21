#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
docker compose config --quiet
docker compose up -d --wait --wait-timeout 120 db
node infra/scripts/smoke.mjs
