#!/bin/sh
# Source from a local launch script at the repository root.
set -eu
umask 077
dir="${GAWAMO_LOCAL_DIR:-$HOME/.gawamo-local}"
mkdir -p "$dir"
if [ ! -f "$dir/keys.env" ]; then
    tmp=$(mktemp "$dir/keys.XXXXXXXX")
    {
        printf 'APP_MAIL_KEY=%s\n' "$(openssl rand -base64 32)"
        printf 'APP_MFA_KEY=%s\n' "$(openssl rand -base64 32)"
        printf 'APP_OBJECT_USER=%s\n' "$(openssl rand -hex 10)"
        printf 'APP_OBJECT_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    } > "$tmp"
    ln "$tmp" "$dir/keys.env"
    rm -f "$tmp"
fi
while IFS='=' read -r key value; do
    case "$key" in
        APP_MAIL_KEY|APP_MFA_KEY|APP_OBJECT_USER|APP_OBJECT_PASSWORD) export "$key=$value" ;;
        *) echo "Unexpected local key name" >&2; exit 1 ;;
    esac
done < "$dir/keys.env"
export APP_LOCAL_MAIL_DIR="$dir/mail"
