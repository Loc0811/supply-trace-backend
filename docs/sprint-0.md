# Sprint 0 execution record

## Decisions
- User-generated Spring Boot 4.0.10 / Java 21 retained; springdoc pinned to requested 3.0.3.
- Maven 3.10.2 failed before build initialization; wrapper uses 3.9.12 with SHA-256 computed after verifying upstream SHA-512.
- Docker Desktop located via user's Start Menu shortcut; no global PATH/settings changes.
- Removed inspected old postgres-db container and its postgres:16-alpine image, per explicit user request. Preserved study_postgres_data volume.
- MinIO legacy image/binary endpoints denied/gone; pinned official source is built locally.
- GeoBoundaries historical dataset contains 64 features including separate Côn Đảo. Combined its disjoint polygon geometry into historical Bà Rịa–Vũng Tàu for the approved 63-area demo. Exact commit/hash, source/citation and transformation are included next to GeoJSON.
- Technical safeguards added to DDL for immutable receipts, correct actual quantities, recipient POD, tenant-safe role links, source consistency and batch preparation equality.
- V2's seq_id does not prove commit-order event delivery; do not implement a high-water cursor that skips late commits.

## Test evidence
- RED: fresh schema test reported 0 tables instead of 65 and missing permission_bundles.
- GREEN: initial schema/seed tests and generated context test: 3 passed on PostgreSQL/Kafka/Redis Testcontainers.
- RED: HTTP tests rejected protected Swagger, missing ProblemDetail and absent province index (4 expected failures).
- Final build/runtime checks: pending until recorded after execution.

## Deferred
Sprint 1 authentication/RBAC; future outbox workers, GPS consumers, STOMP subscriptions, file upload verification and AI APIs. Sprint 6 tables are not present.

## Independent review fixes
- Added internal goods_receipts.creation_transaction_id xid8 DEFAULT pg_current_xact_id(). Initial POD links are inserted in the receipt transaction only; later INSERT and every UPDATE/DELETE are rejected.
- A regression test committed a receipt and reproduced removable POD before the fix. The final implementation covers deletion and later attachment insertion.
- Kafka bootstrap default follows KAFKA_PORT; application listens on 127.0.0.1 unless SERVER_ADDRESS overrides it.
- Startup helper discovers per-user Docker Desktop CLI if Docker is not in PATH.
- Independent reviewer rechecked both fixes and found no remaining important issue within that review scope.

## Final verified outcome
- Maven Wrapper `verify`: BUILD SUCCESS; 19 tests, 0 failures, 0 errors, 0 skipped (real PostgreSQL/Kafka/Redis Testcontainers).
- Local packaged backend started successfully on localhost:8080; Actuator health UP with PostgreSQL, Redis, Kafka and private MinIO bucket.
- Swagger UI and /v3/api-docs: HTTP 200. Unauthenticated /api/v1/private: HTTP 401 ProblemDetail.
- Local Compose database: 65 core tables; Flyway V1/V2 successful. Kafka: 6 requested topics present.
- Four long-running Compose services healthy; kafka-init/minio-init exit 0 intentionally.
- Existing study_postgres_data volume preserved. No legacy source repositories modified.
- Runtime process ID is recorded in ignored .local/runtime.pid; logs in .local/runtime.{out,err}.log.
- Auth/RBAC application flows and workers remain later sprints. Historical boundaries and local single-node setup are not production-readiness claims.

## Pre-Sprint 1 review (2026-12-11)

- Fix now: product_mappings.approved_by must reference users(id); system_roles, company_roles, workspace_roles and activity_types accept only ACTIVE/INACTIVE. Add V3; never rewrite applied V1/V2. Existing invalid rows must fail migration rather than be silently corrected.
- Defer duplicate single-column indexes: redundant writes/storage, but no demonstrated load bottleneck at this stage. Inspect full/partial predicates before removing any index; keep integrity constraints.
- Sprint 1: configure CSRF together with the JWT transport. For the planned stateless Authorization: Bearer API, disable CSRF before exposing auth POST endpoints and test POST/security behavior. Reassess CSRF if authentication later uses cookies automatically sent by browsers. Keep Sprint 0 deny-all defaults until auth is implemented.
- Sprint 4: goods_receipts.creation_transaction_id is a PostgreSQL-internal xid8 trigger column. Do not map it in JPA or provide it on INSERT; keep DEFAULT pg_current_xact_id().
- Defer display-name cleanup: historical VN-SG remains Ho Chi Minh. Change DB via a later migration and GeoJSON together if standardizing to TP. Hồ Chí Minh; retain stable codes/IDs.
- Before a new application launch, inspect the 8080 listener. .local/runtime.pid may be stale or reused: verify the process identity/path before stopping anything; never kill by a saved PID alone.
- Sprint 5 LAN demo: SERVER_ADDRESS=0.0.0.0 exposes the backend for phone access via the computer's LAN IP. Keep database/cache/broker/storage loopback bindings; check Windows firewall. Remove the override after the demo if no longer needed.
- No Git repository is initialized in this project; no commit or branch was created by this review.

### Verification of the pre-Sprint 1 fixes
- RED: all five new regression tests failed against V1/V2 because invalid approvers/statuses were accepted (5 failures, 0 errors).
- GREEN: DatabaseConstraintTests passed all 16 tests after V3. First full run hit a Kafka Testcontainers startup failure: /tmp/testcontainers_start.sh: Text file busy (container exit 126); no application assertion failure.
- Retried complete ./mvnw.cmd -B verify after identifying the container startup error: BUILD SUCCESS; 24 tests, 0 failures, 0 errors, 0 skipped.
- Upgrade probe against the existing local V2 database: BEGIN, all five ALTER TABLE statements succeeded, ROLLBACK. No demo data or Flyway history was changed by the probe. V3 will be applied officially on the next backend startup.
- Applied files unchanged: V1 SHA256 4043A9C1B5B9A08A046EDB803C1AB5D0655CC237D1E5621D354CF74105694204; V2 SHA256 B4496680CF55E58AE6BF799F02AC3B0C472ED4B3564A7EB85E08919E0DD86517.
