# Sprint 0 — Nền tảng dự án và hạ tầng local

## 1. Mục tiêu và phạm vi

Chuẩn bị nền tảng để các module nghiệp vụ có thể được triển khai độc lập: project Java/Spring Boot, dependency, hạ tầng Docker, schema PostgreSQL/Flyway, dữ liệu nền, cấu hình HTTP/health/Swagger và dữ liệu địa giới.

- Đầu ra: backend khởi động được trên máy cá nhân; PostgreSQL, Redis, Kafka KRaft, MinIO sẵn sàng; Flyway tạo schema và seed thành công.
- Nền tảng đã chọn: Java 21, Spring Boot 4.0.10, Maven Wrapper 3.9.12. Các phiên bản cũ trong master plan không ghi đè lựa chọn thực tế này.
- Ngoài phạm vi: endpoint auth/RBAC nghiệp vụ, quản lý công ty/workspace, worker nghiệp vụ AI/GPS, công bố QR và UI.
- Trạng thái chức năng: đã có bàn giao; bằng chứng lịch sử nằm ở phụ lục. Đây không phải khẳng định các dịch vụ đang chạy ở thời điểm mở tài liệu.
- Branch tích hợp đề xuất: `chore/sprint-0`. Các tên task branch/commit bên dưới là kế hoạch tổ chức công việc, không phải lịch sử Git đã được tạo lại.

## 2. Danh sách task và thứ tự thực hiện

| Task | Nội dung | Phụ thuộc | Task branch | Commit đề xuất |
|---|---|---|---|---|
| S0-01 | Skeleton và dependency | Không | `chore/s0-01-bootstrap` | `chore(build): initialize Java 21 backend and dependencies` |
| S0-02 | Docker Compose và script local | S0-01 | `chore/s0-02-local-infra` | `chore(infra): add PostgreSQL Redis Kafka and MinIO stack` |
| S0-03 | Schema lõi Flyway | S0-01 | `feat/s0-03-core-schema` | `feat(database): add core traceability schema` |
| S0-04 | Seed quyền và danh mục | S0-03 | `feat/s0-04-reference-data` | `feat(database): seed permissions bundles units and areas` |
| S0-05 | Cấu hình nền tảng API | S0-01, S0-02 | `chore/s0-05-api-platform` | `chore(platform): configure validation security and API docs` |
| S0-06 | Lookup địa giới offline | S0-01, S0-04 | `feat/s0-06-province-index` | `feat(geo): load historical province spatial index` |
| S0-07 | Toàn vẹn dữ liệu bổ sung | S0-03, S0-04 | `fix/s0-07-schema-integrity` | `fix(database): add approval foreign key and status checks` |
| S0-08 | Bàn giao nền tảng | S0-02 đến S0-07 | `docs/s0-08-handover` | `docs(sprint0): record setup decisions and verification` |

### S0-01 — Skeleton và dependency

- Công việc: thống nhất Java/Spring Boot; giữ Maven Wrapper; khai báo Security, JPA, PostgreSQL, Flyway, Redis, Kafka, WebSocket, Actuator, Validation, Lombok, springdoc, JWT, AWS S3 SDK, JTS và ZXing.
- Phạm vi file: `pom.xml`, `.mvn/wrapper/`, Maven Wrapper và main application.
- Nghiệm thu: build đóng gói thành công, Java 21, dependency tương thích Boot 4; không đưa credential thật vào source.
- Ranh giới commit: chỉ build/skeleton/dependency; chưa gộp SQL hoặc nghiệp vụ vào commit này.

### S0-02 — Docker Compose và môi trường local

- Công việc: PostgreSQL, Redis, Kafka KRaft, MinIO; giới hạn tài nguyên, healthcheck, volume và port loopback; init topic/bucket; `.env.example`; script khởi động.
- Phạm vi file: `docker-compose.yml`, `infra/minio/`, `scripts/start-infra.ps1`, `.dockerignore`, `.gitignore`, `.env.example`.
- Nghiệm thu: bốn dịch vụ healthy; init job thành công; bucket private; không đụng volume không thuộc dự án.
- Nếu cần nhiều commit: tách Compose/script và source-build MinIO thành hai commit `chore(infra)` có mô tả rõ.

### S0-03 — Schema lõi Flyway

- Công việc: 65 bảng lõi, PK/FK/composite FK, CHECK, unique/partial unique, index; quy tắc receipt/POD và dữ liệu tenant.
- Phạm vi file: migration khởi tạo schema; cấu hình datasource/Flyway/JPA.
- Nghiệm thu: migrate trên DB trắng, FK chặn dữ liệu chéo phạm vi, Hibernate `ddl-auto: validate`; Flyway clean bị tắt.
- Quy tắc hiện tại: V1 đã áp dụng, không chỉnh lại V1 khi làm các sprint sau. Mọi bổ sung phải là migration mới.

### S0-04 — Seed quyền và danh mục

- Công việc: seed 36 permissions, ba bundle, role SYSTEM_ADMIN không kèm account, sáu đơn vị và 63 địa giới lịch sử theo dữ liệu demo.
- Phạm vi file: migration seed và tài liệu nguồn dữ liệu.
- Nghiệm thu: mã quyền/scope đúng ma trận; seed không chứa password/secret; không nhầm dữ liệu lịch sử với địa giới hiện hành.
- Quy tắc hiện tại: V2 đã áp dụng, không chỉnh lại nội dung seed cũ; thay đổi bằng migration tiếp theo.

### S0-05 — Cấu hình nền tảng API

- Công việc: validation, lỗi ProblemDetail, phân trang, Swagger bearer scheme, health PostgreSQL/Redis/Kafka/storage, cấu hình S3 client/presigner và mặc định security đóng.
- Phạm vi file: `config/`, `shared/ApiExceptionHandler.java`, `application.yaml`.
- Nghiệm thu: Swagger/health truy cập được; API chưa mở không bị truy cập trái phép; lỗi không lộ thông tin nhạy cảm.
- Ranh giới commit: cấu hình nền tảng; JWT session và business authorization thuộc Sprint 1.

### S0-06 — Lookup địa giới offline

- Công việc: nạp GeoJSON vào JTS STRtree, kiểm tính hợp lệ, giữ provenance/license/hash và mô tả chuẩn hóa dữ liệu.
- Phạm vi file: `geo/ProvinceIndex.java`, `src/main/resources/geo/`.
- Nghiệm thu: đủ 63 vùng lịch sử theo yêu cầu demo, xử lý tọa độ ngoài phạm vi/không hợp lệ; không công bố cam kết hiệu năng chưa đo.

### S0-07 — Bổ sung ràng buộc sau rà soát

- Công việc: FK `product_mappings.approved_by`, CHECK ACTIVE/INACTIVE cho các bảng role và activity type.
- Phạm vi file: `V3__add_missing_approval_fk_and_status_checks.sql`.
- Nghiệm thu: nâng cấp được từ V2, dữ liệu sai bị chặn; không đổi checksum V1/V2.
- Ranh giới commit: chỉ ràng buộc bổ sung; không gộp dọn index hay thay tên hiển thị địa giới.

### S0-08 — Bàn giao nền tảng

- Công việc: hướng dẫn setup chung trong README; quyết định và bằng chứng theo giai đoạn trong file sprint; ghi các giới hạn local/historical dataset.
- Nghiệm thu: các lệnh setup có thể làm theo, link tài liệu hợp lệ, không có credential thật.
- Bằng chứng test lịch sử được giữ ở phụ lục. Quy trình hiện tại từ Sprint 1 không yêu cầu viết test mới; không chạy lại test trong lần sửa tài liệu này.

## 3. Quy trình Git áp dụng cho mọi sprint

### 3.1. Branch sprint và branch task

- `main` là nhánh ổn định. Mở branch sprint từ một base commit đã xác định, ví dụ `feat/sprint-1`.
- Mỗi task dùng branch ngắn từ HEAD mới nhất của branch sprint sau khi các dependency đã tích hợp.
- Task sau phụ thuộc task trước thì làm tuần tự; không mở tất cả branch từ một HEAD cũ rồi bỏ qua dependency.
- Một task có thể có vài commit nhỏ cùng mục tiêu. Mỗi commit phải có trạng thái build được, không để class gọi dependency chưa tồn tại.
- Review task trước khi tích hợp vào branch sprint; review toàn sprint trước khi đưa vào main.

Ví dụ cho **một checkout sạch**:

```powershell
# Chỉ thực hiện khi working tree đã sạch và main đã ở base commit dự định.
git status --short
git switch main
git switch -c feat/sprint-1

# Bắt đầu task đầu tiên.
git switch -c feat/s1-01-shared-http
```

### 3.2. Commit theo phạm vi, không gom cả sprint

```powershell
# Chọn các hunk đã hoàn thành của file đã được Git theo dõi.
git add -p -- src/main/java/com/supplytrace/shared/ApiExceptionHandler.java

# File mới phải được add bằng đường dẫn cụ thể.
git add -- src/main/java/com/supplytrace/shared/exception/DomainException.java

git diff --cached --check
git diff --cached --stat
git diff --cached
./mvnw.cmd -B '-Dmaven.test.skip=true' package

git commit -m "feat(shared): standardize API errors and request correlation"
```

- Không dùng `git add .` khi working tree có nhiều task đang trộn lẫn.
- Kiểm phần đã stage: không có `.env`, token, password, log, `target/`, `.local/` hoặc file ngoài phạm vi task.
- Không trộn format/refactor, feature, migration và tài liệu không liên quan trong cùng commit.
- Với nhiều task đang cùng sửa một file, stage theo hunk; chưa stage hunk cần dependency của task sau.
- Prefix commit: `feat`, `fix`, `refactor`, `chore`, `docs`; mô tả hành vi cụ thể thay vì `update code` hoặc `finish sprint`.
- Không tự sửa lịch sử commit đã công bố. Việc tách lại thay đổi chưa commit phải được thực hiện thành công việc Git riêng, sau khi xác định base và dependency.

### 3.3. Review và tích hợp

- Mở File changes sau mỗi đợt chỉnh sửa để người dùng thấy diff.
- Review phạm vi, quyền, tenant, dữ liệu nhạy cảm và điều kiện chạy; ghi rõ kiểm chứng nào đã/chưa thực hiện.
- Không viết test mới theo yêu cầu hiện tại; kiểm chứng từng task bằng build và gọi API/DB/Kafka phù hợp. Giữ test đã có.
- PR task nhắm branch sprint; mô tả trigger → hành vi mới → kiểm chứng và giới hạn. Chỉ merge sau review.
- Khi toàn sprint đạt DoD, review từ base đã ghi nhận tới branch sprint rồi tích hợp main. Không gộp tất cả chức năng thành một commit khó đọc.

Ví dụ tích hợp local sau khi task đã được review và working tree sạch:

```powershell
git switch feat/sprint-1
git merge --no-ff feat/s1-01-shared-http
```

Nếu làm qua GitHub, dùng PR với cùng nhánh đích; không thực hiện cả merge local và merge PR cho cùng task.

## 4. Checklist hoàn thành sprint

- [ ] Mỗi task có branch gợi ý, dependency và phạm vi file rõ ràng.
- [ ] Commit gợi ý tách đúng chức năng; không gom các thay đổi không liên quan.
- [ ] Build và các kiểm chứng thủ công cần thiết đã được ghi nhận với thời điểm thực hiện.
- [ ] README chỉ chứa hướng dẫn dùng chung; tài liệu sprint chứa kế hoạch và lịch sử.
- [ ] Không sửa migration đã áp dụng hoặc đưa secret vào Git.
- [ ] Diff được mở để review; sprint chỉ tích hợp main khi được chấp thuận.

Checklist trên dùng để rà kế hoạch và gợi ý commit; không yêu cầu lập bảng theo dõi branch, SHA hoặc lịch sử đã commit.

## Phụ lục — Nhật ký triển khai và kiểm chứng lịch sử

<details>
<summary>Mở bản ghi Sprint 0 và rà soát trước Sprint 1 đã lưu</summary>
### Sprint 0 execution record

#### Decisions
- User-generated Spring Boot 4.0.10 / Java 21 retained; springdoc pinned to requested 3.0.3.
- Maven 3.10.2 failed before build initialization; wrapper uses 3.9.12 with SHA-256 computed after verifying upstream SHA-512.
- Docker Desktop located via user's Start Menu shortcut; no global PATH/settings changes.
- Removed inspected old postgres-db container and its postgres:16-alpine image, per explicit user request. Preserved study_postgres_data volume.
- MinIO legacy image/binary endpoints denied/gone; pinned official source is built locally.
- GeoBoundaries historical dataset contains 64 features including separate Côn Đảo. Combined its disjoint polygon geometry into historical Bà Rịa–Vũng Tàu for the approved 63-area demo. Exact commit/hash, source/citation and transformation are included next to GeoJSON.
- Technical safeguards added to DDL for immutable receipts, correct actual quantities, recipient POD, tenant-safe role links, source consistency and batch preparation equality.
- V2's seq_id does not prove commit-order event delivery; do not implement a high-water cursor that skips late commits.

#### Test evidence
- RED: fresh schema test reported 0 tables instead of 65 and missing permission_bundles.
- GREEN: initial schema/seed tests and generated context test: 3 passed on PostgreSQL/Kafka/Redis Testcontainers.
- RED: HTTP tests rejected protected Swagger, missing ProblemDetail and absent province index (4 expected failures).
- Final build/runtime checks: pending until recorded after execution.

#### Deferred
Sprint 1 authentication/RBAC; future outbox workers, GPS consumers, STOMP subscriptions, file upload verification and AI APIs. Sprint 6 tables are not present.

#### Independent review fixes
- Added internal goods_receipts.creation_transaction_id xid8 DEFAULT pg_current_xact_id(). Initial POD links are inserted in the receipt transaction only; later INSERT and every UPDATE/DELETE are rejected.
- A regression test committed a receipt and reproduced removable POD before the fix. The final implementation covers deletion and later attachment insertion.
- Kafka bootstrap default follows KAFKA_PORT; application listens on 127.0.0.1 unless SERVER_ADDRESS overrides it.
- Startup helper discovers per-user Docker Desktop CLI if Docker is not in PATH.
- Independent reviewer rechecked both fixes and found no remaining important issue within that review scope.

#### Final verified outcome
- Maven Wrapper `verify`: BUILD SUCCESS; 19 tests, 0 failures, 0 errors, 0 skipped (real PostgreSQL/Kafka/Redis Testcontainers).
- Local packaged backend started successfully on localhost:8080; Actuator health UP with PostgreSQL, Redis, Kafka and private MinIO bucket.
- Swagger UI and /v3/api-docs: HTTP 200. Unauthenticated /api/v1/private: HTTP 401 ProblemDetail.
- Local Compose database: 65 core tables; Flyway V1/V2 successful. Kafka: 6 requested topics present.
- Four long-running Compose services healthy; kafka-init/minio-init exit 0 intentionally.
- Existing study_postgres_data volume preserved. No legacy source repositories modified.
- Runtime process ID is recorded in ignored .local/runtime.pid; logs in .local/runtime.{out,err}.log.
- Auth/RBAC application flows and workers remain later sprints. Historical boundaries and local single-node setup are not production-readiness claims.

#### Pre-Sprint 1 review (2026-12-11)

- Fix now: product_mappings.approved_by must reference users(id); system_roles, company_roles, workspace_roles and activity_types accept only ACTIVE/INACTIVE. Add V3; never rewrite applied V1/V2. Existing invalid rows must fail migration rather than be silently corrected.
- Defer duplicate single-column indexes: redundant writes/storage, but no demonstrated load bottleneck at this stage. Inspect full/partial predicates before removing any index; keep integrity constraints.
- Sprint 1: configure CSRF together with the JWT transport. For the planned stateless Authorization: Bearer API, disable CSRF before exposing auth POST endpoints and test POST/security behavior. Reassess CSRF if authentication later uses cookies automatically sent by browsers. Keep Sprint 0 deny-all defaults until auth is implemented.
- Sprint 4: goods_receipts.creation_transaction_id is a PostgreSQL-internal xid8 trigger column. Do not map it in JPA or provide it on INSERT; keep DEFAULT pg_current_xact_id().
- Defer display-name cleanup: historical VN-SG remains Ho Chi Minh. Change DB via a later migration and GeoJSON together if standardizing to TP. Hồ Chí Minh; retain stable codes/IDs.
- Before a new application launch, inspect the 8080 listener. .local/runtime.pid may be stale or reused: verify the process identity/path before stopping anything; never kill by a saved PID alone.
- Sprint 5 LAN demo: SERVER_ADDRESS=0.0.0.0 exposes the backend for phone access via the computer's LAN IP. Keep database/cache/broker/storage loopback bindings; check Windows firewall. Remove the override after the demo if no longer needed.
- No Git repository is initialized in this project; no commit or branch was created by this review.

##### Verification of the pre-Sprint 1 fixes
- RED: all five new regression tests failed against V1/V2 because invalid approvers/statuses were accepted (5 failures, 0 errors).
- GREEN: DatabaseConstraintTests passed all 16 tests after V3. First full run hit a Kafka Testcontainers startup failure: /tmp/testcontainers_start.sh: Text file busy (container exit 126); no application assertion failure.
- Retried complete ./mvnw.cmd -B verify after identifying the container startup error: BUILD SUCCESS; 24 tests, 0 failures, 0 errors, 0 skipped.
- Upgrade probe against the existing local V2 database: BEGIN, all five ALTER TABLE statements succeeded, ROLLBACK. No demo data or Flyway history was changed by the probe. V3 will be applied officially on the next backend startup.
- Applied files unchanged: V1 SHA256 4043A9C1B5B9A08A046EDB803C1AB5D0655CC237D1E5621D354CF74105694204; V2 SHA256 B4496680CF55E58AE6BF799F02AC3B0C472ED4B3564A7EB85E08919E0DD86517.

</details>
