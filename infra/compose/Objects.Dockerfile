FROM rustfs/rustfs:1.1.0@sha256:2b7ab5b97481d4670de29826b09999ec809ad94e1825cec39642023477742620
USER root
RUN --mount=type=tmpfs,target=/root/.cache \
    apk add --no-cache --upgrade busybox=1.37.0-r35 busybox-binsh=1.37.0-r35 ssl_client=1.37.0-r35 \
    && rm -f /var/log/apk.log
USER rustfs
