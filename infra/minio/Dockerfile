FROM golang:1.24-alpine AS build
RUN apk add --no-cache ca-certificates git build-base
ADD https://codeload.github.com/minio/minio/tar.gz/refs/tags/RELEASE.2025-04-22T22-12-26Z /tmp/source.tar.gz
RUN mkdir /src && tar -xzf /tmp/source.tar.gz -C /src --strip-components=1
WORKDIR /src
RUN CGO_ENABLED=0 go build -trimpath -ldflags="-s -w" -o /out/minio .
FROM alpine:3.21
RUN apk add --no-cache ca-certificates && mkdir -p /data
COPY --from=build /out/minio /usr/local/bin/minio
ENTRYPOINT ["minio"]
