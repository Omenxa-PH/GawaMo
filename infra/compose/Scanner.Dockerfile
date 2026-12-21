FROM clamav/clamav:1.5.5@sha256:46eb6eaa5c37f92e472b9347090a5bb09f6d2ed57a0fce36af0843ddea98eddd
ARG SOURCE_DATE_EPOCH
# Use the same locked-account date and temporary cache policy as PostGIS.
RUN --mount=type=tmpfs,target=/root/.cache \
    apk add --no-cache --upgrade busybox=1.38.0-r13 busybox-binsh=1.38.0-r13 ssl_client=1.38.0-r13 \
    && rm -f /var/log/apk.log \
    && test -n "$SOURCE_DATE_EPOCH" \
    && day=$((SOURCE_DATE_EPOCH / 86400)) \
    && sed -i -E "/^klogd:[!*]+:/s/:[0-9]+:/:$day:/" /etc/shadow \
    && grep -Eq "^klogd:[!*]+:$day:" /etc/shadow \
    && test "$(stat -c '%u:%g:%a' /etc/shadow)" = "0:42:640"
