# Rebuild the upstream privilege-drop helper with a patched Go standard library.
FROM --platform=$BUILDPLATFORM golang:1.27.5-alpine3.24@sha256:73ccbb50bd7aee45389a12248d61e76f144a841429551fd6208201b535b09868 AS builder
ADD --checksum=sha256:207a2045e890d3ca3326027c5f585733085960b401a49dbc00e3bb628c054cf8 https://codeload.github.com/tianon/gosu/tar.gz/refs/tags/1.20 /tmp/gosu.tar.gz
WORKDIR /src
RUN tar -xzf /tmp/gosu.tar.gz --strip-components=1 \
    && CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -mod=readonly -trimpath -buildvcs=false -ldflags="-d -w" -o /gosu .

FROM postgis/postgis:18-3.7-alpine@sha256:c4a1cca6bb0bc00169f4956a5b67e89d209babb43fab1771c3a8dffdfc7155f8
ARG SOURCE_DATE_EPOCH
# BusyBox creates the locked klogd account during upgrade. Its day number is
# file content, so BuildKit's timestamp rewriting cannot normalize it.
# Temporary caches keep Rosetta's directories out of the image on arm64 hosts.
RUN --mount=type=tmpfs,target=/root/.cache \
    apk add --no-cache --upgrade busybox=1.37.0-r35 busybox-binsh=1.37.0-r35 \
        ssl_client=1.37.0-r35 krb5-libs=1.22.5-r0 sqlite-libs=3.54.1-r1 \
    && rm -f /var/log/apk.log \
    && test -n "$SOURCE_DATE_EPOCH" \
    && day=$((SOURCE_DATE_EPOCH / 86400)) \
    && sed -i -E "/^klogd:[!*]+:/s/:[0-9]+:/:$day:/" /etc/shadow \
    && grep -Eq "^klogd:[!*]+:$day:" /etc/shadow \
    && test "$(stat -c '%u:%g:%a' /etc/shadow)" = "0:42:640"
COPY --from=builder /gosu /usr/local/bin/gosu
RUN --mount=type=tmpfs,target=/root/.cache \
    --mount=type=tmpfs,target=/var/lib/postgresql/.cache \
    gosu --version && test "$(gosu postgres id -un)" = postgres
