# Sprint 6 — Hardening (`V4`), Quản trị Hệ thống, Rate Limit, DLT Replay & Đóng gói Demo

## 1. Tóm tắt và đầu ra

Hoàn tất chặng cuối để đưa hệ thống từ trạng thái "chạy đủ luồng cốt lõi" lên mức "vững chắc, sẵn sàng trình diễn và bàn giao hoàn chỉnh": bổ sung Flyway migration `V4` cho 2 bảng hardening còn lại trong master plan (`account_tokens`, `ownership_transfer_requests`), triển khai quy trình chuyển chủ sở hữu nội bộ công ty (`7.1`), luồng xác minh email/đặt lại mật khẩu 1 lần, bộ API quản trị `SYSTEM_ADMIN`, giới hạn tần suất phân tán bằng Redis (có fail-open fallback), công cụ xem/replay Dead-Letter Topics (`*.dlt`), script seed dữ liệu **Golden Path 5 phút**, quy trình sao lưu/khôi phục PostgreSQL (`pg_dump`/`pg_restore`), đo tải thật bằng k6 và hoàn thiện `README.md`.

Đầu ra chức năng:

- Flyway migration **`V4__sprint6_hardening_tables.sql`**: thêm 2 bảng `account_tokens` và `ownership_transfer_requests` cùng toàn bộ FK, CHECK, partial unique index (**không sửa `V1`, `V2`, `V3`**).
- Chuyển chủ sở hữu nội bộ công ty (`7.1`): tạo yêu cầu, chấp nhận/từ chối/hủy trong hạn, chuyển `companies.owner_user_id` + role mặc định `Company Owner` nguyên tử để chủ cũ có thể rời công ty hợp lệ.
- Token tài khoản 1 lần (`account_tokens`): yêu cầu & xác minh email, yêu cầu & đặt lại mật khẩu (thu hồi toàn bộ `auth_sessions` khi đổi mật khẩu).
- Module `admin` (`SYSTEM_ADMIN`): xem toàn bộ công ty, tạm khóa/mở khóa công ty (`SYSTEM:company.suspend`), tạm khóa/mở khóa tài khoản (`SYSTEM:user.suspend` + ngắt ngay phiên JWT/WebSocket), tra cứu `audit_logs` toàn hệ thống (`SYSTEM:audit.view_all`), xem và replay Dead-Letter Topics (`domain.events.dlt`, `gps.telemetry.dlt`, `ai.extraction.dlt`).
- Distributed Rate Limiting (Redis + local fallback fail-open) bảo vệ endpoint Auth, Public QR và GPS ingestion.
- Bộ đóng gói vận hành & trình diễn: `scripts/seed-golden-path.ps1` (kịch bản 5 phút 4 công ty đủ 3 chế độ vận chuyển), `scripts/backup-db.ps1`, `scripts/restore-db.ps1`, kịch bản đo tải k6 (`perf/qr-load.js`, `perf/gps-load.js`) kèm báo cáo số đo thật trên máy cá nhân, và `README.md` hoàn chỉnh.

Nền tảng & ràng buộc cố định: Java 21, Spring Boot 4.0.10, Jackson 3, PostgreSQL + Flyway (`V1`, `V2`, `V3` tuyệt đối giữ nguyên checksum; chỉ bổ sung `V4`), Hibernate `ddl-auto: validate`, Modular Monolith 4 tầng, DTO `record`, Lombok `@RequiredArgsConstructor`. Không viết test tự động mới; giữ nguyên các test nền đã có; mọi số liệu hiệu năng/backup phải là kết quả đo thật, không tự ước lượng.

## 2. Trạng thái và quy ước triển khai

- Trạng thái hiện tại: **Chưa triển khai** (phụ thuộc Sprint 1–5 đã hoàn tất).
- Branch tích hợp sprint: `feat/sprint-6`.
- Quy trình Git tuân thủ mục 3 của [sprint0.md](sprint0.md).
- Chính sách an toàn bảo mật: token đặt lại mật khẩu / xác minh email tuyệt đối không trả về trong HTTP response public và không ghi vào `audit_logs`; môi trường dev local chưa có SMTP chỉ phát sự kiện log phát triển có cờ cấu hình riêng (`app.auth.dev-log-account-tokens=false` mặc định).

## 3. Thứ tự task, branch và commit

| Task | Chức năng | Phụ thuộc | Task branch | Commit đề xuất |
|---|---|---|---|---|
| S6-01 | Flyway `V4` (`account_tokens`, `ownership_transfer_requests`) | Sprint 5 | `feat/s6-01-hardening-migration` | `feat(database): add V4 migration for account tokens and ownership transfers` |
| S6-02 | Chuyển chủ sở hữu nội bộ công ty (`7.1`) | S6-01 | `feat/s6-02-ownership-transfer` | `feat(company): implement two-step company ownership transfer` |
| S6-03 | Xác minh email & Đặt lại mật khẩu (`account_tokens`) | S6-01 | `feat/s6-03-account-tokens` | `feat(identity): add one-time email verification and password reset tokens` |
| S6-04 | Module `admin`: API `SYSTEM_ADMIN` & Audit toàn hệ thống | Sprint 5 | `feat/s6-04-system-admin` | `feat(admin): expose system admin moderation and audit endpoints` |
| S6-05 | Distributed Rate Limiting (Redis + fail-open fallback) | Sprint 5 | `feat/s6-05-rate-limiting` | `feat(platform): add Redis rate limiting with safe local fallback` |
| S6-06 | Dead-Letter Topic Inspector & Replay API (`*.dlt`) | S6-04 | `feat/s6-06-dlt-replay` | `feat(platform): add admin dead-letter inspection and controlled replay` |
| S6-07 | Seed Golden Path, Backup/Restore & k6 Load Scripts | S6-02 đến S6-06 | `chore/s6-07-demo-ops-pack` | `chore(ops): add golden path seed, DB backup/restore and k6 scripts` |
| S6-08 | Chốt báo cáo hiệu năng, README & Bàn giao cuối dự án | S6-07 | `docs/s6-08-final-handover` | `docs(sprint6): finalize README, benchmark report and handover` |

## 4. Chi tiết task và tiêu chí nghiệm thu

### S6-01 — Migration `V4__sprint6_hardening_tables.sql`

**Phạm vi file:** `src/main/resources/db/migration/V4__sprint6_hardening_tables.sql`.

**Công việc:**

- Tạo bảng `account_tokens`:
  - `id uuid PRIMARY KEY`, `user_id uuid NOT NULL FK -> users(id) ON DELETE RESTRICT`, `purpose varchar(30) NOT NULL CHECK (purpose IN ('EMAIL_VERIFICATION','PASSWORD_RESET'))`, `token_hash varchar(128) NOT NULL UNIQUE`, `created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP`, `expires_at timestamptz NOT NULL`, `used_at timestamptz`.
  - `CHECK (expires_at > created_at)`, indexes `(user_id, purpose)` và `(expires_at)`.
- Tạo bảng `ownership_transfer_requests`:
  - `id uuid PRIMARY KEY`, `company_id uuid NOT NULL FK -> companies(id) ON DELETE RESTRICT`, `from_user_id uuid NOT NULL FK -> users(id) ON DELETE RESTRICT`, `to_user_id uuid NOT NULL FK -> users(id) ON DELETE RESTRICT`, `status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED','REJECTED','CANCELLED','EXPIRED'))`, `created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP`, `expires_at timestamptz NOT NULL`, `resolved_at timestamptz`.
  - `CHECK (from_user_id <> to_user_id)`, `CHECK (expires_at > created_at)`, Partial Unique Index `PUQ (company_id) WHERE status = 'PENDING'`.

**Tiêu chí nghiệm thu:**

- Flyway nâng cấp sạch từ V3 lên V4 trên DB hiện có; tổng số bảng nghiệp vụ đủ **67 bảng** đúng [DESIGN_MASTER_PLAN_V2.md](../../DESIGN_MASTER_PLAN_V2.md); checksum `V1`/`V2`/`V3` không thay đổi.

**Commit gợi ý:** `feat(database): add V4 migration for account tokens and ownership transfers`

---

### S6-02 — Chuyển chủ sở hữu nội bộ công ty (`7.1`)

**Phạm vi file:** `modules/company/{api,application,domain,infrastructure}/` (`OwnershipTransfer*`).

**Endpoints & Quyền:**

- `POST /api/v1/companies/{companyId}/ownership-transfers` (chỉ đúng `companies.owner_user_id` hiện tại): tạo yêu cầu chuyển cho `toUserId` (phải là nhân viên đang `ACTIVE` cùng công ty, `expiresAt` mặc định 72 giờ).
- `POST /api/v1/companies/{companyId}/ownership-transfers/{transferId}/cancel` (chủ cũ hủy).
- `POST /api/v1/companies/{companyId}/ownership-transfers/{transferId}/accept|reject` (chỉ đúng `to_user_id` được chỉ định).

**Công việc:**

- Khi `accept` trong **1 ACID Transaction** (khóa `companies (FOR UPDATE)` → `ownership_transfer_requests (FOR UPDATE)`):
  1. Kiểm tra yêu cầu còn `PENDING`, chưa quá `expires_at` (theo giờ DB), `companies.owner_user_id == from_user_id`, và `to_user_id` vẫn là nhân viên `ACTIVE` cùng công ty.
  2. Cập nhật `companies.owner_user_id = to_user_id`.
  3. Chuyển role mặc định `Company Owner` (`is_system_default = true`): gán cho membership của chủ mới (nếu chưa có) và gỡ khỏi membership chủ cũ.
  4. Đánh dấu `ownership_transfer_requests.status = 'ACCEPTED', resolved_at = now()`.
  5. Ghi `audit_logs("COMPANY_OWNERSHIP_TRANSFERRED")` + `outbox_events("COMPANY_OWNERSHIP_TRANSFERRED")`.
- Sau bước này, chủ cũ có thể gọi `POST /api/v1/companies/{companyId}/leave` bình thường, còn chủ mới được bảo vệ bởi Owner Guard.

**Tiêu chí nghiệm thu:**

- Không tạo được 2 yêu cầu chuyển `PENDING` cùng lúc cho 1 công ty (`409`); người ngoài công ty hoặc đã `SUSPENDED/LEFT` không nhận chuyển được (`422`); không hỗ trợ chuyển workspace sang công ty khác (`7.1`).

**Commit gợi ý:** `feat(company): implement two-step company ownership transfer`

---

### S6-03 — Xác minh Email & Đặt lại mật khẩu (`account_tokens`)

**Phạm vi file:** `modules/identity/{api,application,domain,infrastructure}/` (`AccountToken*`, cập nhật `AuthController` & `SecurityConfiguration`).

**Endpoints & Quyền:**

- `POST /api/v1/auth/verify-email/request` (`isAuthenticated()`): tạo token `EMAIL_VERIFICATION` (TTL 24h, lưu SHA-256 hash).
- `POST /api/v1/auth/verify-email/confirm` (`permitAll()`): tiêu thụ 1 lần bằng cập nhật có điều kiện (`WHERE token_hash = ? AND purpose = 'EMAIL_VERIFICATION' AND used_at IS NULL AND expires_at > CURRENT_TIMESTAMP`) → đặt `users.email_verified_at = now()`.
- `POST /api/v1/auth/password-reset/request` (`permitAll()`): luôn trả `202 Accepted` kể cả khi email không tồn tại (chống dò email); nếu tài khoản `ACTIVE` thì sinh token `PASSWORD_RESET` (TTL 30 phút).
- `POST /api/v1/auth/password-reset/confirm` (`permitAll()`): tiêu thụ token 1 lần, kiểm tra mật khẩu mới <= 72 UTF-8 bytes, cập nhật `password_hash` (BCrypt cost 12), **thu hồi toàn bộ `auth_sessions` đang mở của user** (`PASSWORD_CHANGED`), ngắt kết nối WebSocket đang mở, ghi `audit_logs`.

**Tiêu chí nghiệm thu:**

- Một token chỉ dùng được đúng 1 lần (dùng lần 2 trả `400/422`); đặt lại mật khẩu làm vô hiệu toàn bộ JWT/refresh token cũ ngay lập tức.

**Commit gợi ý:** `feat(identity): add one-time email verification and password reset tokens`

---

### S6-04 — Module `admin`: Quản trị hệ thống (`SYSTEM_ADMIN`) & Audit toàn hệ thống

**Phạm vi file:** `modules/admin/{api,application,infrastructure}/` (`AdminController`, `AdminService`, `AdminQueryRepository`).

**Endpoints & Quyền:**

- `GET /api/v1/admin/companies` (`@authz.canSystem('SYSTEM:company.view_all')`, phân trang + lọc theo `status`, `keyword`).
- `POST /api/v1/admin/companies/{companyId}/suspend|reactivate` (`@authz.canSystem('SYSTEM:company.suspend')`): khóa/mở khóa công ty (ghi `audit_logs`, làm mất hiệu lực toàn bộ quyền công ty/workspace ngay lập tức).
- `POST /api/v1/admin/users/{userId}/suspend|reactivate` (`@authz.canSystem('SYSTEM:user.suspend')`): khóa/mở khóa tài khoản (cấm admin tự khóa chính mình; khi khóa đồng thời thu hồi toàn bộ `auth_sessions` với `ADMIN_REVOKE` và ngắt WebSocket).
- `GET /api/v1/admin/audit-logs` (`@authz.canSystem('SYSTEM:audit.view_all')`, phân trang + lọc theo `companyId`, `workspaceId`, `action`, `entityType`, `entityId`, `from`, `to`).
- `GET /api/v1/companies/{companyId}/audit-logs` (`@authz.canCompany(#companyId,'COMPANY:audit.view')`): xem audit log trong đúng phạm vi công ty mình.

**Tiêu chí nghiệm thu:**

- Nhân viên/chủ công ty thường gọi `/api/v1/admin/**` bị chặn `403`; khóa user làm mất truy cập API & WebSocket tức thì dù JWT còn hạn.

**Commit gợi ý:** `feat(admin): expose system admin moderation and audit endpoints`

---

### S6-05 — Distributed Rate Limiting (Redis + Fail-Open Fallback)

**Phạm vi file:** `shared/web/RateLimitFilter.java`, `shared/web/RateLimitService.java`, `config/RateLimitProperties.java`, `application.yaml`.

**Công việc:**

- Áp dụng giới hạn tần suất dùng Redis atomic Lua script (Fixed/Sliding Window hoặc Token Bucket) cho 3 nhóm đường dẫn nhạy cảm (có thể tắt/chỉnh ngưỡng qua cấu hình):
  - `auth` (`/api/v1/auth/login`, `/register`, `/refresh`, `/password-reset/**`): theo IP (VD: 20 req/phút).
  - `public-trace` (`/api/v1/public/trace/**`): theo IP (VD: 120 req/phút).
  - `gps` (`/api/v1/trips/*/gps`): theo `userId` (VD: 60 req/phút).
- Vượt ngưỡng trả **`429 Too Many Requests`** chuẩn RFC 7807 `ProblemDetail` kèm header `Retry-After`.
- **Chính sách khi Redis lỗi (đúng mục 4.1 master plan):** Fail-open có **in-memory local fallback** giới hạn nhẹ để ứng dụng không sập khi Redis tạm ngừng mà vẫn tránh quá tải vô hạn.

**Tiêu chí nghiệm thu:**

- Bắn quá ngưỡng nhận `429` có `Retry-After`; tắt container Redis API vẫn hoạt động bình thường qua fallback.

**Commit gợi ý:** `feat(platform): add Redis rate limiting with safe local fallback`

---

### S6-06 — Dead-Letter Topic Inspector & Replay API (`*.dlt`)

**Phạm vi file:** `modules/admin/{api,application,infrastructure}/` (`DltController`, `DltManagementService`).

**Endpoints & Quyền:**

- `GET /api/v1/admin/dlt/{topic}` (`@authz.canSystem('SYSTEM:audit.view_all')`): chỉ chấp nhận 3 topic hợp lệ (`domain.events.dlt`, `gps.telemetry.dlt`, `ai.extraction.dlt`); đọc xem trước các bản ghi lỗi gần nhất (partition, offset, key, timestamp, header lỗi an toàn).
- `POST /api/v1/admin/dlt/{topic}/replay` (`@authz.canSystem('SYSTEM:audit.view_all')`): nhận `(partition, offset)` hoặc batch giới hạn (tối đa 20 bản ghi) → phát lại vào topic gốc tương ứng (`domain.events`, `gps.telemetry`, `ai.extraction`), ghi `audit_logs("DLT_REPLAYED")`.

**Tiêu chí nghiệm thu:**

- Không đọc được topic ngoài whitelist; phát lại message lỗi sang topic gốc được consumer xử lý lại an toàn (không tạo bản ghi trùng nhờ `processed_events` / `source_event_id`).

**Commit gợi ý:** `feat(platform): add admin dead-letter inspection and controlled replay`

---

### S6-07 — Bộ Đóng gói Vận hành & Demo (`Golden Path Seed`, `Backup/Restore`, `k6`)

**Phạm vi file:** `scripts/seed-golden-path.ps1`, `scripts/backup-db.ps1`, `scripts/restore-db.ps1`, `perf/qr-load.js`, `perf/gps-load.js`.

**Công việc:**

- **`scripts/seed-golden-path.ps1`:** Gọi trực tiếp REST API (không chèn lậu bỏ qua nghiệp vụ!) dựng nhanh toàn bộ kịch bản kể chuyện 5 phút:
  - 4 công ty: **A (Đà Lạt Xanh — `SUPPLY+TRANSPORT`)**, **B (Siêu thị Sạch — `DISTRIBUTION+TRANSPORT`)**, **C (Cửa hàng Hữu cơ — `DISTRIBUTION`)**, **D (Vận tải Miền Nam — `TRANSPORT`)**.
  - Sản phẩm, mapping `APPROVED`, chu kỳ "Rau cải vụ Đông" + "Dâu tây", mẫu nhật ký v1/v2, nhật ký đã duyệt, chứng nhận đã duyệt.
  - Đơn 1 (B đấu thầu 100kg rau cải, `SUPPLIER_ARRANGED`) + Đơn 2 (C đặt 50kg dâu tây, `SUPPLIER_ARRANGED`) gom lên 1 chuyến 3PL `BIDDING` (D thắng, sẵn sàng chạy `gps-simulator.ps1`) + Đơn 3 (`BUYER_PICKUP` để B dùng xe nhà `INTERNAL` tới kho A lấy).
  - In ra tóm tắt IDs/URLs cần dùng cho demo (không in secret hệ thống).
- **`scripts/backup-db.ps1` & `scripts/restore-db.ps1`:** Chạy `pg_dump -Fc` ra thư mục `.local/backups/` (ignored khỏi Git) và khôi phục bằng `pg_restore --clean --if-exists` vào DB sạch để kiểm chứng khả năng phục hồi dữ liệu.
- **`perf/qr-load.js` & `perf/gps-load.js`:** Kịch bản **k6** đo 2 luồng nóng nhất trên máy cá nhân:
  1. `qr-load.js`: đo p50/p95/p99 & req/s của `GET /api/v1/public/trace/{token}` trong 2 chế độ: **có Redis cache** vs **tắt Redis (fallback DB)**.
  2. `gps-load.js`: mô phỏng nhiều xe đẩy đồng thời `POST /api/v1/trips/{id}/gps` vào Kafka pipeline.

**Tiêu chí nghiệm thu:**

- Chạy `seed-golden-path.ps1` trên DB sạch tạo đủ kịch bản 5 phút; `backup-db.ps1` → xóa dữ liệu → `restore-db.ps1` khôi phục toàn vẹn 100%; chạy k6 xuất được số liệu thật.

**Commit gợi ý:** `chore(ops): add golden path seed, DB backup/restore and k6 scripts`

---

### S6-08 — Báo cáo Hiệu năng Thực tế, Hoàn thiện `README.md` & Bàn giao Cuối dự án

**Phạm vi file:** `README.md`, `docs/sprint6.md`.

**Công việc:**

- Ghi rõ cấu hình máy demo (CPU, RAM, OS, Docker limits) và kết quả đo thật của `qr-load.js` / `gps-load.js`, cùng bằng chứng backup–restore vào phụ lục `docs/sprint6.md` (trung thực giới hạn local single-node).
- Hoàn thiện `README.md` gọn sạch dùng chung toàn dự án: kiến trúc tổng quan, cách chạy local 1 lệnh, cấu hình chuyển MinIO → Cloudflare R2, cấu hình Anthropic API key, cách chạy `seed-golden-path.ps1`, `gps-simulator.ps1`, 3 trang Micro-Demo UI, và quy trình `backup-db.ps1` / `restore-db.ps1`.

**Commit gợi ý:** `docs(sprint6): finalize README, benchmark report and handover`

---

## 5. Checkpoint và Gate tích hợp cuối dự án

### Checkpoint A — Sau S6-03
- Flyway `V4` nâng cấp sạch; đủ **67 bảng** đúng thiết kế; chuyển sở hữu công ty `7.1` và token 1 lần hoạt động chuẩn không rò rỉ token.

### Checkpoint B — Sau S6-06
- Bộ API `SYSTEM_ADMIN`, Redis Rate Limiting (kèm fail-open fallback) và DLT Replay hoạt động ổn định.

### Checkpoint C — Nghiệm thu toàn hệ thống (Sau S6-08)
- Chạy trọn kịch bản **Golden Path 5 phút** (seed → AI PDF → đấu thầu → gom chuyến 3 kịch bản → Live GPS Map → nhận thiếu 98/100kg + nhận 0kg → Public QR Trace → đổi tên công ty cập nhật QR).
- Backup & Restore PostgreSQL xác minh thành công; có số đo k6 thật kèm thông số máy; `V1`/`V2`/`V3`/`V4` toàn vẹn, không có secret/credential trong Git.

## 6. Theo dõi branch/commit thực tế

| Task | Branch thực tế | Base SHA | Commit SHA | Kiểm chứng thực tế | PR / Review / Trạng thái |
|---|---|---|---|---|---|
| S6-01 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S6-02 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S6-03 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S6-04 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S6-05 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S6-06 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S6-07 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S6-08 | Chưa ghi nhận | — | — | — | Chưa thực hiện |

## 7. Trạng thái hoàn tất V1

Hoàn thành Sprint 6 đồng nghĩa hoàn tất toàn bộ phạm vi V1 đã chốt tại [DESIGN_MASTER_PLAN_V2.md](../../DESIGN_MASTER_PLAN_V2.md). Các tính năng đã thống nhất ngoài phạm vi V1 (ứng dụng Android tài xế chính thức, thanh toán/công nợ, xuất kho/bán hàng, chia/gộp lô, đa điểm lấy M-pickup, giám sát nhiệt độ lạnh, triển khai Kubernetes/multi-node) được giữ lại cho giai đoạn V2.
