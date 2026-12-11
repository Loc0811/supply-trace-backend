FROM golang:1.24-alpine AS build
RUN apk add --no-cache ca-certificates git build-base
ADD https://codeload.github.com/minio/mc/tar.gz/refs/tags/RELEASE.2025-04-16T18-13-26Z /tmp/source.tar.gz
RUN mkdir /src && tar -xzf /tmp/source.tar.gz -C /src --strip-components=1
WORKDIR /src
RUN CGO_ENABLED=0 go build -trimpath -ldflags="-s -w" -o /out/mc .
FROM alpine:3.21
RUN apk add --no-cache ca-certificates && mkdir -p /data
COPY --from=build /out/mc /usr/local/bin/mc
ENTRYPOINT ["mc"]
