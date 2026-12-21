#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
umask 077
if [ -e .env ]; then
    echo ".env already exists. Keeping your current settings."
    exit 0
fi
temp=$(mktemp .env.XXXXXXXX)
trap 'rm -f "$temp"' EXIT
while IFS= read -r line; do
    case "$line" in
        *_PASSWORD=) line="$line$(openssl rand -hex 32)" ;;
    esac
    printf '%s\n' "$line" >> "$temp"
done < .env.example
ln "$temp" .env
