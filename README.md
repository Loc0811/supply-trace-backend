# Supply Trace Backend — Sprint 0

Java 21 / Spring Boot **4.0.10**, Maven Wrapper **3.9.12**, springdoc **3.0.3**.
Source of business design: `../DESIGN_MASTER_PLAN_V2.md`; this user-selected Boot 4 stack supersedes its Boot 3.4 dependency table.

## Run locally (Windows)

1. Start Docker Desktop in Linux-container mode. Install Java 21.
2. Copy `.env.example` to `.env` if absent; replace all placeholder secrets. An ignored `.env` with generated local credentials was created during setup; retrieve local MinIO credentials there, never commit it.
3. Run `./scripts/start-infra.ps1` (or `docker compose up -d`; the two init services exit 0 on success). Use `-DockerCommand '<absolute docker.exe path>'` if Docker is not in PATH.
4. Run `./mvnw.cmd test` — uses fresh PostgreSQL/Kafka/Redis Testcontainers, not your development DB.
5. Run `./mvnw.cmd spring-boot:run` from the project root.

| Service | Local endpoint |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui/index.html |
| OpenAPI | http://localhost:8080/v3/api-docs |
| Health | http://localhost:8080/actuator/health |
| PostgreSQL | localhost:5432 / DB_NAME / DB_USER from .env |
| Redis | localhost:6379 |
| Kafka | localhost:9092 (inside Compose: kafka:19092) |
| MinIO S3 | http://localhost:9000 |
| MinIO Console | http://localhost:9001 |

All published infrastructure ports bind to 127.0.0.1. Change host ports in `.env` if another application uses them. Images alone do not occupy ports; running containers/processes do.

## Dependencies

- Spring Security + OAuth2 Resource Server supplies Nimbus JOSE/JWT. Authentication/RBAC endpoints belong to Sprint 1; Sprint 0 permits only GET Swagger/OpenAPI/health and denies all other paths. There is no default login.
- AWS SDK v2 BOM 2.60.3 / S3 + presigner, JTS 1.20.0 + GeoJSON reader, ZXing core/javase 3.5.4.
- Springdoc stays exactly 3.0.3 per request.
- Existing Boot 4 Flyway starter/PostgreSQL module, Lombok and Testcontainers are retained.

## Local storage

MinIO upstream old images/binaries returned denied/gone during setup. `infra/minio/Dockerfile*` builds the pinned official MinIO/mc release sources locally, without third-party forks. Initial build needs network and time; subsequent starts reuse local images. Local historical releases are for the isolated demo, not a production-security endorsement.

Bucket `supply-trace` is private. To use R2 set S3_ENDPOINT, S3_REGION=auto, S3_BUCKET, S3_ACCESS_KEY, S3_SECRET_KEY and the compatible path-style configuration in `.env`; verify against the real R2 account before deployment. Do not put signed URLs in DB.

## Database

- V1 creates **65 core tables** with FK/composite FK, checks, partial unique indexes and critical receipt/source guards.
- V2 seeds **36 permissions**, 3 business bundles, 6 units and 63 historical demo areas. Common COMPANY permissions are not tied to business bundles. SYSTEM_ADMIN role is seeded, but no privileged user or password is created.
- `account_tokens` and `ownership_transfer_requests` remain Sprint 6.
- V3 adds the mapping approver FK and ACTIVE/INACTIVE checks on system/company/workspace roles and activity types; applied V1/V2 are unchanged.
- Hibernate uses `ddl-auto: validate`; Flyway clean is disabled.
- DB constraints do not replace Sprint 1–4 authorization/state-machine/locking logic.
- `outbox_events.seq_id` is an insertion sequence, **not** commit order or a cross-publisher ordering guarantee. Per-aggregate publication/consumer version checks remain later work.

## Geography

See `src/main/resources/geo/README.md` and bundled upstream metadata/citation. The dataset is explicitly a historical 63-area demo, not current administrative geography. JTS index is built at startup and validated; no unmeasured <1ms guarantee is claimed.

## Topics and local persistence

`domain.events`, `gps.telemetry`, `ai.extraction`, and corresponding `.dlt` topics are created with 3 partitions and replication factor 1. This is single-node local infrastructure, not HA. PostgreSQL/Kafka/MinIO use project-owned named volumes; Redis is disposable cache.

Use `docker compose down` to stop while preserving volumes. `docker compose down -v` deletes project data and should only be used intentionally. Existing unrelated Docker volumes were preserved.

## Scope

This milestone supplies infrastructure, migrations, dependency wiring, safe HTTP defaults, health and GeoJSON loading. No business/auth/GPS worker/WebSocket flow is claimed implemented. Check `docs/sprint-0.md` for verification evidence and remaining work.
