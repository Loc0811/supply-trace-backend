# Sprint 1 — Tài khoản, công ty, workspace và phân quyền

## 1. Tóm tắt và đầu ra

Cho phép người dùng đăng ký/đăng nhập, tạo hoặc gia nhập một công ty, bật gói chức năng, tham gia nhiều workspace qua công ty và sử dụng quyền được cấp đúng phạm vi. Bổ sung audit, idempotency và outbox để các sprint nghiệp vụ tiếp theo dùng lại.

Đầu ra chức năng:

- JWT access/refresh, rotation, reuse detection, logout và bootstrap admin theo biến môi trường.
- Company/membership/join requests, owner guards và ba bundle SUPPLY/TRANSPORT/DISTRIBUTION.
- Workspace/company participation, permission ceiling, bổ nhiệm nhân viên và quản lý vai trò.
- Live RBAC ba phạm vi, chống leo quyền, khung ABAC cho Trip.
- Lỗi API/correlation ID/phân trang, audit, idempotency và Kafka outbox.

Giới hạn: chưa triển khai sản phẩm, nhật ký, chứng nhận/AI worker, đơn/đấu thầu, vận chuyển/GPS, nhập kho, Public QR hoặc UI. Khung evaluator không đồng nghĩa API vận chuyển đã tồn tại.

Nền tảng: Java 21, Spring Boot 4.0.10, Jackson 3; Hibernate validate; V1/V2/V3 đã khóa. Không viết test mới theo yêu cầu hiện tại; không xóa các test cũ.

## 2. Trạng thái và cách đọc kế hoạch

- Chức năng đã có bàn giao; xem phụ lục A để đọc code và bằng chứng đã ghi theo ngày. Không suy diễn bằng chứng cũ thành kiểm chứng runtime hiện tại.
- Branch sprint hiện dùng: `feat/sprint-1`.
- Bảng task dưới đây là cách chia chức năng/commit để triển khai sạch. Nó không tự tạo ra branch, PR hoặc SHA trong Git.
- Working tree hiện có thay đổi chưa commit của nhiều task. Không chuyển nhánh, reset, gom toàn bộ hoặc rewrite lịch sử chỉ để làm bảng kế hoạch trông như đã hoàn thành.
- Trong lần cập nhật tài liệu này chỉ chỉnh Markdown; không thực hiện các lệnh Git bên dưới.
- Quy trình branch/stage/review chung nằm ở mục 3 của [sprint0.md](sprint0.md).

## 3. Thứ tự task, branch và commit

Branch tích hợp: `feat/sprint-1`. Mỗi task branch tạo từ HEAD mới nhất của branch tích hợp sau khi dependency đã được merge; các task chia nhỏ commit theo chức năng, không chia cơ học toàn bộ Entity rồi toàn bộ Controller.

| Task | Chức năng | Phụ thuộc | Task branch | Commit đề xuất |
|---|---|---|---|---|
| S1-01 | Shared HTTP | Sprint 0 | `feat/s1-01-shared-http` | `feat(shared): standardize API errors and correlation` |
| S1-02 | Audit | S1-01 | `feat/s1-02-audit` | `feat(audit): persist sanitized business audit records` |
| S1-03 | Idempotency | S1-01 | `feat/s1-03-idempotency` | `feat(idempotency): add canonical request replay` |
| S1-04 | Outbox/Kafka publisher | S1-02 | `feat/s1-04-outbox` | `feat(outbox): publish transactional events to Kafka` |
| S1-05 | Đăng ký | S1-01, S1-02 | `feat/s1-05-registration` | `feat(identity): register normalized email accounts` |
| S1-06 | Login/JWT/session/logout | S1-05 | `feat/s1-06-auth-sessions` | `feat(identity): authenticate JWT with live sessions` |
| S1-07 | Refresh rotation/reuse | S1-06 | `feat/s1-07-refresh-rotation` | `feat(identity): rotate refresh sessions and detect reuse` |
| S1-08 | Engine RBAC live | S1-06 | `feat/s1-08-live-rbac` | `feat(access): evaluate live scoped permissions` |
| S1-09 | Bootstrap/me/catalog quyền | S1-08 | `feat/s1-09-actor-context` | `feat(identity): expose actor context and bootstrap admin` |
| S1-10 | Company/membership | S1-03, S1-04, S1-08 | `feat/s1-10-company-members` | `feat(company): manage company membership lifecycle` |
| S1-11 | Business bundles | S1-10 | `feat/s1-11-business-bundles` | `feat(company): manage business bundles with guards` |
| S1-12 | Workspace/partner | S1-11 | `feat/s1-12-workspace-partners` | `feat(workspace): manage owner and partner participation` |
| S1-13 | Ceiling/nhân viên workspace | S1-12 | `feat/s1-13-workspace-access` | `feat(workspace): manage permission ceilings and members` |
| S1-14 | Vai trò/chống leo quyền | S1-13 | `feat/s1-14-role-management` | `feat(access): manage roles without privilege escalation` |
| S1-15 | Khung Trip ABAC | S1-08 | `feat/s1-15-trip-abac` | `feat(access): add relationship checks for trip access` |
| S1-16 | Chuẩn hóa constructor | S1-14, S1-15 | `refactor/s1-16-lombok` | `refactor(di): use Lombok for dependency-only constructors` |
| S1-17 | Kiểm chứng/bàn giao | S1-01 đến S1-16 | `docs/s1-17-handover` | `docs(sprint1): document flows and verification evidence` |

> Khi dựng lại chuỗi commit từ code hiện có, một file có thể chứa hunk thuộc nhiều task. Ví dụ `AuthController` của task đăng ký chưa gọi ActorProfileService của task S1-09. Chỉ stage phiên bản/hunk đúng dependency của task hiện tại; không add nguyên file cuối cùng nếu làm commit sớm bị thiếu class/bean. Nếu cần sắp xếp lại code để mỗi commit build được, đó là một công việc triển khai/Git riêng, không thực hiện trong lần sửa tài liệu này.

## 4. Chi tiết task và tiêu chí nghiệm thu

### S1-01 — Shared HTTP: lỗi, correlation và phân trang

**Phạm vi file:** `shared/exception/, shared/web/, shared/ApiExceptionHandler.java` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Tạo DomainException và các lỗi 404/409/422; xử lý lỗi xác thực/phân quyền bằng ProblemDetail.
- Gắn correlation ID hợp lệ vào MDC/response, dọn MDC sau request; tạo PageResponse ổn định.

**Tiêu chí nghiệm thu:**

- Lỗi không lộ stack trace, SQL, password/token; phân biệt 401 và 403.
- Header correlation không được dùng thay danh tính; trang mặc định/tối đa theo cấu hình.

**Commit gợi ý, theo thứ tự:**

- `feat(shared): standardize API errors and correlation`
- `feat(shared): add stable pagination responses`


### S1-02 — Audit cùng transaction nghiệp vụ

**Phạm vi file:** `shared/audit/` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Thêm AuditLog, repository và AuditLogService với propagation MANDATORY.
- Lọc đệ quy key nhạy cảm; gắn actor/scope/entity/correlation ID.

**Tiêu chí nghiệm thu:**

- Rollback nghiệp vụ không để audit thành công giả.
- Không lưu password, refresh token, secret trong audit details.

**Commit gợi ý, theo thứ tự:**

- `feat(audit): persist sanitized business audit records`


### S1-03 — Idempotency cho lệnh ghi quan trọng

**Phạm vi file:** `shared/idempotency/` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Canonical JSON, SHA-256 request hash, key gắn user/operation và thời hạn 24 giờ.
- Advisory transaction lock; xử lý replay COMPLETED, payload mismatch và request đang xử lý.
- Ghi response và nghiệp vụ trong cùng transaction; không lưu response nhạy cảm.

**Tiêu chí nghiệm thu:**

- Cùng key/cùng nội dung trả lại status/body cũ; khác nội dung hoặc đang xử lý trả 409.
- Annotation chỉ đánh dấu; endpoint thực sự phải gọi IdempotencyService.

**Commit gợi ý, theo thứ tự:**

- `feat(idempotency): add canonical request replay`


### S1-04 — Transactional Outbox và Kafka publisher

**Phạm vi file:** `shared/outbox/, config/SchedulingConfiguration.java, application.yaml, .env.example` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Enqueue eventId/envelope cùng transaction nghiệp vụ.
- Poll PENDING đến hạn hoặc lease PROCESSING hết hạn bằng FOR UPDATE SKIP LOCKED, không dùng high-water cursor seq_id.
- Gửi Kafka chờ ack, cập nhật theo lease; exponential backoff và FAILED sau ngưỡng retry.

**Tiêu chí nghiệm thu:**

- Đổi tên/hành động phát event có thể quan sát ở topic; rollback không phát sự kiện nghiệp vụ chưa commit.
- Có thể nhận lại lease sau lỗi; tài liệu nêu at-least-once và consumer cần deduplicate eventId.

**Commit gợi ý, theo thứ tự:**

- `feat(outbox): enqueue events in business transactions`
- `feat(outbox): publish leased events with retries`


### S1-05 — Đăng ký tài khoản

**Phạm vi file:** `modules/identity/{api,application,domain,infrastructure}/, SecurityConfiguration` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Bổ sung User/UserStatus và repository; DTO normalize email trim/lowercase, validate tên/password.
- BCrypt cost 12, kiểm giới hạn UTF-8 của password, tạo ACTIVE và ghi audit.
- Ở task này controller chỉ cần endpoint đăng ký; context/roles được ghép ở task sau.

**Tiêu chí nghiệm thu:**

- Register 201, email trùng không phân biệt hoa thường trả 409.
- Response không có password/hash; không tự đánh dấu email đã xác minh.

**Commit gợi ý, theo thứ tự:**

- `feat(identity): register normalized email accounts`


### S1-06 — Login, JWT, phiên live và logout

**Phạm vi file:** `identity AuthService/TokenService/CurrentActorProvider/AuthSession/SessionValidationFilter, config/AuthProperties.java, SecurityConfiguration, .env.example` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Tạo session/family, refresh ngẫu nhiên 256 bit; chỉ lưu SHA-256.
- JWT HS256 sub/sid/email, TTL theo env; bật method security, stateless Bearer, tắt CSRF theo cơ chế xác thực đã chọn.
- SessionValidationFilter sau JWT kiểm user/session; CurrentActorProvider chỉ đọc SecurityContext.
- Logout phiên hiện tại hoặc mọi thiết bị; giữ constructor tính dummyHash trong AuthService.

**Tiêu chí nghiệm thu:**

- Login/me/logout chạy được; JWT sai, user/phiên hết hiệu lực trả 401.
- Không có secret hardcode, quyền đóng băng trong JWT hoặc header tự khai thay actor.

**Commit gợi ý, theo thứ tự:**

- `feat(identity): authenticate JWT with live sessions`
- `feat(identity): revoke current and all-device sessions`


### S1-07 — Refresh rotation và reuse detection

**Phạm vi file:** `AuthService.refresh, AuthSession, AuthSessionRepository` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Tìm theo refresh hash; khóa user và SELECT session FOR UPDATE trước rotation.
- Tạo session mới cùng family, đánh dấu session cũ ROTATED/replaced/revoked.
- Reuse thu hồi toàn family và audit; bảo đảm phản hồi 401 không rollback thu hồi.

**Tiêu chí nghiệm thu:**

- Refresh hợp lệ trả cặp token mới; access của session cũ mất hiệu lực.
- Dùng lại refresh cũ trả 401 và access của session con cùng family cũng bị chặn.

**Commit gợi ý, theo thứ tự:**

- `feat(identity): rotate refresh sessions and detect reuse`


### S1-08 — Authorization engine ba phạm vi

**Phạm vi file:** `modules/access/application/AuthorizationService.java, infrastructure/AccessQueryRepository.java, domain/CompanyActor.java` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Một native EXISTS query mỗi phạm vi system/company/workspace, kiểm toàn bộ trạng thái active và scope permission.
- Company permission giao với bundle đang bật; workspace giao ceiling, bundle, membership và role.
- Dùng bean @authz qua @PreAuthorize; không cache RBAC.

**Tiêu chí nghiệm thu:**

- Cross-tenant bị 403; thu hồi quyền, membership hoặc bundle có hiệu lực với JWT cũ.
- Chủ công ty không bypass trạng thái active/bundle; scope SYSTEM không lọt vào COMPANY/WORKSPACE.

**Commit gợi ý, theo thứ tự:**

- `feat(access): evaluate live scoped permissions`


### S1-09 — Bootstrap admin, hồ sơ và catalog quyền

**Phạm vi file:** `SystemAdminBootstrapRunner, AdminRoleService/SystemRoleRepository, ActorProfileService, PermissionCatalogService, AuthController.me, AccessController` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Bootstrap chỉ khi đủ env và email chưa tồn tại; không nâng quyền/đổi password user đã có.
- Ghép /auth/me với user, system roles, company, bundle và workspace đang tham gia.
- Cung cấp catalog permission active để tạo vai trò; không cho client tạo mã quyền hệ thống.

**Tiêu chí nghiệm thu:**

- Không cấu hình bootstrap thì không có account/password mặc định.
- Me trả dữ liệu công khai; context hiển thị không thay thế kiểm quyền cho từng API.

**Commit gợi ý, theo thứ tự:**

- `feat(identity): bootstrap configured system administrator`
- `feat(access): expose actor context and permission catalog`


### S1-10 — Công ty, gia nhập và vòng đời nhân viên

**Phạm vi file:** `modules/company/{api,application,domain,infrastructure}/` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Tạo company + owner membership + role mặc định tám quyền chung trong transaction; hỗ trợ Idempotency-Key.
- Join/approve/reject; khóa user ứng viên trước kiểm tra membership/chèn bản ghi để tránh hai công ty duyệt cùng người.
- Suspend/reactivate/leave, owner guards; LEFT thu hồi workspace memberships.
- Đổi tên ghi audit và COMPANY_RENAMED vào outbox.

**Tiêu chí nghiệm thu:**

- Một tài khoản chỉ có một membership chưa rời, kể cả membership suspended.
- Hai lần duyệt cạnh tranh chỉ một thành công; chủ không bị suspend/tự rời khi chưa chuyển sở hữu.

**Commit gợi ý, theo thứ tự:**

- `feat(company): create companies with owner membership`
- `feat(company): approve join requests with applicant locking`
- `feat(company): manage employee lifecycle and owner guards`


### S1-11 — Gói chức năng kinh doanh

**Phạm vi file:** `CompanyService.bundle, CompanyOperationsRepository, CompanyController` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Enable/disable đúng ba mã SUPPLY/TRANSPORT/DISTRIBUTION, ghi audit và giữ lịch sử bật/tắt.
- Chặn disable theo workspace, đơn/lô hoặc chuyến đang mở; dùng company lock thống nhất với tạo workspace.

**Tiêu chí nghiệm thu:**

- Không tạo permission/bundle tùy ý; quyền theo bundle thay đổi tức thì.
- Không tắt DISTRIBUTION khi còn workspace chưa archive; các nghiệp vụ vận hành đang mở được bảo vệ.

**Commit gợi ý, theo thứ tự:**

- `feat(company): manage business bundles with guards`


### S1-12 — Workspace và công ty đối tác

**Phạm vi file:** `modules/workspace/{api,application,domain,infrastructure}/` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Tạo workspace khi đủ DISTRIBUTION/quyền; tạo owner participation, ceiling 10 quyền, membership và Workspace Admin; hỗ trợ Idempotency-Key.
- Đối tác gửi request; host duyệt/reject; rejoin tái dùng participation LEFT.
- Đổi tên ghi WORKSPACE_RENAMED vào outbox; danh sách chỉ trong phạm vi công ty tham gia.

**Tiêu chí nghiệm thu:**

- Không tạo được workspace khi chưa đủ bundle/quyền.
- Duyệt công ty không tự cấp quyền cho mọi nhân viên; không tạo participation trùng.

**Commit gợi ý, theo thứ tự:**

- `feat(workspace): create owner workspaces atomically`
- `feat(workspace): manage partner join and rejoin requests`


### S1-13 — Ceiling và nhân viên workspace

**Phạm vi file:** `WorkspaceService.ceiling/assign/revoke/companyStatus và API/repository tương ứng` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Host cấp/thu hồi permission ceiling scope WORKSPACE active.
- Chỉ công ty đối tác cử nhân viên ACTIVE của chính mình; revoke giữ lịch sử.
- Owner company không bị remove/suspend; remove thu hồi nhân viên và ceiling; reassign không khôi phục role cũ.

**Tiêu chí nghiệm thu:**

- Không thu hồi settings.manage trong ceiling của owner company.
- JWT cũ bị chặn sau thu hồi ceiling, remove đối tác hoặc nhân viên rời công ty; rejoin không hồi sinh quyền cũ.

**Commit gợi ý, theo thứ tự:**

- `feat(workspace): manage partner permission ceilings`
- `feat(workspace): assign scoped employees and revoke access`


### S1-14 — Vai trò và chống leo quyền

**Phạm vi file:** `access Role/CompanyRole/WorkspaceRole, RoleService/RoleOperationsRepository, CompanyRoleController/WorkspaceRoleController/RoleDtos` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Tạo/sửa role, thay permissions và gán roles cho membership đúng company/participation.
- Company grant không vượt permission caller đang có và bundle hiện tại; workspace grant không vượt ceiling.
- Bảo vệ Company Owner; INACTIVE → ACTIVE phải validate lại quyền đã lưu.

**Tiêu chí nghiệm thu:**

- Role/member UUID ngoài scope không truy cập được.
- Không lách quyền bằng kích hoạt role đã tắt; không sửa/gỡ role owner gây mất quyền cốt lõi.

**Commit gợi ý, theo thứ tự:**

- `feat(access): manage scoped company and workspace roles`
- `fix(access): validate privilege limits on role activation`


### S1-15 — Khung ABAC Trip

**Phạm vi file:** `TripAccessEvaluator, các query Trip trong AccessQueryRepository` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Bốn cổng kiểm tra manage/dispatch/drive/view kết hợp RBAC với organizer, carrier/award, assignment, stop và trạng thái.
- Phân biệt supplier tổ chức và buyer pickup; INTERNAL không yêu cầu award thuê ngoài.
- Ghi rõ scoped projection/GPS/state transition sẽ do module vận chuyển thực hiện sau.

**Tiêu chí nghiệm thu:**

- Chỉ có quyền chưa đủ để thao tác Trip không có quan hệ phù hợp.
- Khung không được diễn giải thành API/GPS vận chuyển đã hoàn thành.

**Commit gợi ý, theo thứ tự:**

- `feat(access): add relationship checks for trip access`


### S1-16 — Tận dụng Lombok đúng chỗ

**Phạm vi file:** `Constructor các service/controller/repository thuần DI; tài liệu constructor` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Thay constructor chỉ inject bằng RequiredArgsConstructor; dependency giữ private final.
- Giữ constructor có logic như dummyHash/TransactionTemplate, Entity, exception và compact constructor DTO.
- Không thêm framework DI hoặc đổi nghiệp vụ, API, transaction.

**Tiêu chí nghiệm thu:**

- Build được; AuthService không yêu cầu inject bean String cho dummyHash.
- Diff chỉ thể hiện refactor constructor/import/annotation phù hợp, không lẫn feature.

**Commit gợi ý, theo thứ tự:**

- `refactor(di): use Lombok for dependency-only constructors`


### S1-17 — Kiểm chứng và bàn giao

**Phạm vi file:** `README.md, docs/sprint1.md, OpenApiConfiguration và sửa runtime cần thiết` (đường dẫn Java tương đối trong `src/main/java/com/supplytrace/`).

**Công việc:**

- Build không test; chạy backend/Swagger và đối chiếu auth, tenant, ceiling, role activation, approval cạnh tranh, idempotency/outbox.
- Ghi bằng chứng thực tế theo ngày và giới hạn; không đánh dấu pass cho thao tác chưa chạy.
- README giữ hướng dẫn dùng chung; file sprint giữ kế hoạch, hướng dẫn code và lịch sử.
- Review diff, không commit credential; xử lý tương thích Windows trong commit tooling riêng khi cần.

**Tiêu chí nghiệm thu:**

- Lệnh spring-boot:run hoạt động; Swagger có bearer scheme và nhóm endpoint đúng phạm vi.
- Có bằng chứng hoặc ghi rõ chưa kiểm chứng; gợi ý commit phản ánh đúng chức năng và phạm vi thay đổi.

**Commit gợi ý, theo thứ tự:**

- `fix(build): support Maven run on Vietnamese Windows paths`
- `docs(sprint1): document flows and verification evidence`


## 5. Checkpoint và gate tích hợp

### Checkpoint A — Sau S1-04

- Shared HTTP, audit, idempotency và outbox build độc lập trên schema Sprint 0.
- Chưa mở endpoint nghiệp vụ chưa có authorization phù hợp.

### Checkpoint B — Sau S1-09

- Register/login/refresh/logout/me chạy được; không có secret/password mặc định.
- Session revoke có hiệu lực ngay; engine quyền có query live đúng scope.

### Checkpoint C — Sau S1-13

- Tạo/gia nhập công ty và workspace đúng luồng; owner, bundle và ceiling guards hoạt động.
- Không có hai company memberships chưa rời cho một user; rejoin không hồi sinh quyền ngoài dự tính.

### Checkpoint D — Trước tích hợp main

- Role activation không leo quyền; idempotency không tạo bản ghi lặp; outbox được broker ack.
- V1/V2/V3 không đổi; entity validate; không có secret trong staged diff.
- Rà soát dependency và phạm vi từng task; dùng commit gợi ý để tách thay đổi theo chức năng.
- Mở File changes, review từng task và toàn sprint; chỉ merge theo quy trình được chấp thuận.

## 6. Ranh giới với các sprint tiếp theo

Danh mục/sản xuất/nhật ký/chứng nhận thuộc Sprint 2; đơn/đấu thầu/lô thuộc Sprint 3; chuyến/GPS/POD/nhập kho thuộc Sprint 4; QR/WebSocket/demo thuộc Sprint 5; hardening/chuyển sở hữu/khôi phục mật khẩu theo master plan thuộc Sprint 6.

Khi bắt đầu sprint mới, tạo `docs/sprintN.md` với cùng cấu trúc: mục tiêu → phạm vi → task/dependency → task branch → commit cụ thể → nghiệm thu/checkpoint → commit gợi ý → bằng chứng theo ngày. Không cập nhật README bằng báo cáo từng sprint.

## Phụ lục A. Hướng dẫn code và bằng chứng đã lưu

<details>
<summary>Mở hướng dẫn luồng hoạt động, ý nghĩa file và bản ghi bàn giao</summary>

### Sprint 1 — Hướng dẫn đọc code và bàn giao

#### 1. Phạm vi

Sprint này triển khai backend tài khoản, phiên đăng nhập, công ty, workspace, RBAC/khung ABAC, audit, idempotency và outbox. Chỉ sửa `supply-trace-backend`, trên nhánh `feat/sprint-1`.

- Giữ Java 21, Spring Boot 4.0.10, Jackson 3, PostgreSQL, Flyway và Hibernate `ddl-auto: validate`.
- Không sửa V1, V2, V3. Sprint này không cần migration mới. V3 đã được Flyway áp dụng trên DB local khi backend khởi động.
- Không viết thêm test sau yêu cầu mới của người dùng; giữ các test đã có. Kiểm chứng bằng build, khởi động thật, HTTP API và truy vấn DB/Kafka. Không diễn giải kết quả build thành kết quả test.
- Yêu cầu gốc lưu tại [yêu cầu Sprint 1 gốc](#phụ-lục-b-yêu-cầu-sprint-1-gốc).
- Luồng nghiệp vụ nền: `../DESIGN_MASTER_PLAN_V2.md`. Các quyết định Boot 4 và cấu hình Sprint 0 được giữ nguyên.

#### 2. Bản đồ kiến trúc: bắt đầu đọc từ đâu?

```mermaid
flowchart TD
    R[HTTP request] --> C[CorrelationIdFilter]
    C --> J[Spring Security: kiểm chữ ký JWT, issuer, thời hạn]
    J --> S[SessionValidationFilter: đọc user và phiên còn hiệu lực]
    S --> P[PreAuthorize: AuthorizationService kiểm quyền live]
    P --> API[api: Controller + record DTO]
    API --> APP[application: Service + transaction]
    APP --> D[domain: JPA Entity + Enum]
    APP --> I[infrastructure: Repository + SQL]
    I --> DB[(PostgreSQL)]
    APP --> A[AuditLogService]
    APP --> O[OutboxService]
    O --> DB
    DB --> POLL[OutboxPoller: claim và Kafka ack]
    POLL --> K[Kafka]
```

Bốn tầng của mỗi module có nhiệm vụ khác nhau:

| Tầng | Làm gì? | Ví dụ |
|---|---|---|
| `api` | Nhận HTTP, validate record DTO, kiểm quyền và trả DTO | `CompanyController`, `CompanyDtos` |
| `application` | Điều phối nghiệp vụ, đặt ranh giới transaction, gọi service module khác | `CompanyService` |
| `domain` | Biểu diễn bản ghi lõi, trạng thái và thay đổi dữ liệu | `Company`, `CompanyStatus` |
| `infrastructure` | Thao tác PostgreSQL bằng JPA hoặc SQL có tham số | `CompanyRepository`, `CompanyOperationsRepository` |

Không trả JPA Entity ra API. Các bảng nối và danh sách được truy vấn bằng SQL rõ cột, trả record phân trang với nội dung dữ liệu công khai; không lấy password hash hoặc refresh hash vào response. Controller không truy cập repository. Module khác gọi application service, không inject business repository của nhau. `AccessQueryRepository` là nơi đọc xuyên module để đánh giá quyền/quan hệ.

#### 3. Những cú pháp Java/Spring cần hiểu trước

| Cú pháp | Ý nghĩa trong dự án |
|---|---|
| `record` | DTO có cấu trúc cố định; Java tạo constructor và accessor như `input.name()` |
| `@RestController` | Spring gọi phương thức Java khi URL/method khớp, rồi chuyển kết quả thành JSON |
| `@Valid`, `@NotBlank`, `@Email`, `@Size` | Chặn dữ liệu sai ngay tại cửa vào; lỗi DTO trả 400 |
| Constructor injection | Spring truyền bean qua constructor; constructor chỉ inject được Lombok sinh từ các dependency `final` |
| `@Transactional` | Các bước ghi DB thành công/rollback cùng nhau; không phải mỗi repository tự commit riêng |
| `readOnly=true` | Khai báo nghiệp vụ đọc; không dùng làm cơ chế phân quyền |
| `Propagation.MANDATORY` | Chỉ được chạy trong transaction đã mở; dùng khi audit/outbox phải đi cùng nghiệp vụ |
| `@Entity`, `@Table`, `@Id` | Ánh xạ Java với bảng và khóa chính PostgreSQL |
| `@Version` | Hibernate phát hiện cập nhật dựa trên phiên bản dữ liệu cũ |
| `PESSIMISTIC_WRITE`, `FOR UPDATE` | Chờ và khóa bản ghi khi cần tuần tự hóa thao tác cạnh tranh |
| `@PreAuthorize` | Chặn trước khi gọi controller nếu biểu thức kiểm quyền trả false |
| `@authz` | Tên bean của `AuthorizationService`, dùng trong biểu thức phân quyền |
| `Optional` | Giá trị có thể tồn tại hoặc không; `orElseThrow` chuyển trường hợp không có thành lỗi rõ ràng |
| Lombok `@RequiredArgsConstructor` | Sinh constructor cho field `final` chưa được gán; dùng cho constructor chỉ inject dependency |
| Lombok `@Getter`, `@NoArgsConstructor` | Sinh getter/constructor JPA lúc biên dịch; không sinh API công khai cho password |
| `@JdbcTypeCode(SqlTypes.JSON)` | Ghi chuỗi JSON vào cột `jsonb`, dùng cho audit, idempotency, outbox |

#### 4. Bước 1 — HTTP, lỗi nghiệp vụ và correlation ID

Luồng: request → `CorrelationIdFilter` → controller/service → exception → `ApiExceptionHandler` → `application/problem+json`.

`X-Correlation-Id` là nhãn theo dõi, tuyệt đối không phải danh tính. Chỉ chấp nhận 1–100 ký tự chữ, số, `.`, `_`, `-`; nếu thiếu hoặc không hợp lệ thì tự tạo UUID. Filter đưa ID vào MDC để code audit dùng cùng ID, trả lại header rồi khôi phục MDC trong `finally`. Servlet dùng lại thread nên bỏ bước dọn này có thể làm request sau mang ID của request trước. Không tự truyền MDC sang Kafka worker trong Sprint này.

Các lỗi được phân biệt:

- **400**: DTO, JSON hoặc tham số không đọc được.
- **401**: không có JWT hợp lệ hoặc phiên/tài khoản không còn hợp lệ.
- **403**: đã xác thực nhưng không đủ quyền.
- **404**: không tìm thấy tài nguyên trong phạm vi yêu cầu.
- **409**: dữ liệu xung đột, key idempotency không khớp hoặc cập nhật cạnh tranh cần gửi lại.
- **422**: dữ liệu đọc được nhưng quy tắc nghiệp vụ không cho phép, ví dụ chủ công ty tự rời.

Chỉ đưa thông báo chủ động chọn làm thông tin công khai vào `DomainException`. Không gửi SQL, stack trace, password hoặc token vào lỗi. Lỗi ở security filter dùng `SecurityProblemWriter`, vì chưa đi vào controller advice.

`PageResponse` ổn định JSON phân trang: `content`, `page`, `size`, `totalElements`, `totalPages`. Trang bắt đầu từ 0. Cấu hình hiện tại mặc định 20, tối đa 100; SQL danh sách thêm `LIMIT/OFFSET` và thứ tự cố định.

#### 5. Bước 2 — Đăng ký và audit

Đọc theo thứ tự: `AuthController.register` → `AuthDtos.Register` → `IdentityService.register` → `UserRepository` → `AuditLogService`.

1. DTO trim email, đổi chữ thường bằng `Locale.ROOT`; trim tên.
2. Validation kiểm tra email, tên, password. Service kiểm tra thêm giới hạn BCrypt **72 byte UTF-8**, không chỉ 72 ký tự.
3. Tìm email đã có; unique index không phân biệt hoa/thường trong DB chặn cả hai request đăng ký đồng thời.
4. BCrypt cost 12 tạo password hash. Chỉ hash được lưu vào `users`.
5. Tạo user `ACTIVE`; không tự xác nhận email.
6. Ghi `USER_REGISTERED` vào `audit_logs` trong cùng transaction.
7. Trả `UserView`, không trả Entity và không trả password hash.

`AuditLogService` lọc đệ quy các key chứa `password`, `token`, `secret`, kể cả trong object/list lồng nhau. Caller vẫn phải chọn dữ liệu audit tối thiểu: bộ lọc không thể nhận ra một secret bị cố tình đặt dưới một tên không nhạy cảm.

#### 6. Bước 3 — Đăng nhập, JWT và actor hiện tại

`AuthService.login` kiểm BCrypt và trạng thái user, khóa user để tuần tự hóa thay đổi phiên, tạo session với `family_id` mới, sinh refresh token ngẫu nhiên 256 bit rồi ký access JWT.

| Thành phần | Nhiệm vụ |
|---|---|
| Access JWT | Chứng minh token do server ký; TTL mặc định 15 phút |
| `sub` | UUID tài khoản |
| `sid` | UUID session trong DB |
| `email` | Thông tin tài khoản tại lúc ký; không phải quyền |
| `iss`, `iat`, `exp` | Nguồn phát hành và thời gian |
| Refresh token | Chuỗi ngẫu nhiên dùng đổi cặp token; TTL mặc định 7 ngày |
| `refresh_token_hash` | SHA-256 hex; chỉ giá trị này nằm trong DB |

Không đặt role/quyền vào JWT. `SecurityConfiguration` dùng Nimbus HS256, stateless Bearer, tắt form/basic login và CSRF vì không xác thực bằng cookie tự gửi. Nếu đổi sang cookie sau này phải đánh giá lại CSRF.

Sau khi Spring xác minh JWT, `SessionValidationFilter` kiểm tra `users.status=ACTIVE`, session thuộc đúng user, `revoked_at IS NULL`, `expires_at > now()`. Filter đặt `ActorPrincipal` vào SecurityContext. `CurrentActorProvider` chỉ đọc principal này; không đọc `X-User-Id`/`X-Company-Id` hoặc header tự khai.

`GET /auth/me` trả hồ sơ công khai, system roles hiện có, công ty active, bundle đang bật và workspace công ty đang tham gia. Danh sách workspace công ty tham gia không có nghĩa nhân viên được mọi quyền ở những workspace đó; các API vẫn kiểm quyền riêng.

`SystemAdminBootstrapRunner` mặc định không tạo admin. Khi cả email/password bootstrap được cấu hình và email chưa tồn tại, runner tạo user và gọi `AdminRoleService` gán `SYSTEM_ADMIN`. Nếu email đã tồn tại, runner không đổi password, không nâng quyền tài khoản đó. Sau khi bootstrap thành công nên bỏ password bootstrap khỏi cấu hình chạy thường ngày.

#### 7. Bước 4 — Refresh rotation và logout

Ví dụ: lần login tạo session **S1**, refresh lần đầu tạo **S2** cùng family.

```text
Refresh token của S1
  → tìm user qua SHA-256
  → khóa user
  → SELECT session theo hash FOR UPDATE
  → S1 hợp lệ: tạo S2, đặt S1 ROTATED + revoked_at + replaced_by_session_id
  → trả access/refresh mới của S2
```

Nếu token S1 xuất hiện lần nữa, server coi là reuse: thu hồi các session còn chưa bị thu hồi trong family, ghi audit và trả 401. Các session đã ROTATED/LOGOUT giữ nguyên revoked_at và revocation_reason, nên dấu vết thu hồi cũ không bị ghi đè. `@Transactional(noRollbackFor=BadCredentialsException.class)` ở `refresh` là có chủ đích: exception trả 401 **không được rollback việc thu hồi vừa ghi**. Các lỗi DB khác vẫn rollback.

Access của S1 mất hiệu lực ngay sau rotation vì session S1 đã bị thu hồi. Reuse S1 còn làm access của S2 mất hiệu lực. Hai request refresh đồng thời dùng cùng token có thể dẫn tới thu hồi family: client phải chỉ refresh một lần tại một thời điểm.

Logout mặc định thu hồi `sid` hiện tại. JSON `{"allDevices":true}` thu hồi mọi session của user. Các thay đổi phiên cùng khóa user nên không tạo session mới chen giữa kiểm tra và thu hồi.

#### 8. Bước 5 — RBAC live và khung ABAC

Mỗi lần kiểm quyền dùng một câu `EXISTS` có tham số cho phạm vi tương ứng. Không cache RBAC trong Redis, không lazy-load chuỗi Entity để quyết định quyền.

##### Quyền hệ thống

User active ∩ gán system role ∩ role active ∩ role có quyền ∩ permission `SYSTEM` active.

##### Quyền công ty

User active ∩ company active ∩ membership active/chưa rời ∩ permission `COMPANY` active ∩ quyền chung hoặc bundle chứa quyền đang bật ∩ (chủ công ty hoặc có role active gán quyền).

Chủ sở hữu được quyền theo bundle công ty bật; họ không vượt qua yêu cầu user/company/membership active. Tạo công ty chỉ gán 8 quyền chung vào role mặc định; các quyền chức năng được quyết định động qua bundle.

##### Quyền workspace

User/company/membership active ∩ workspace active ∩ công ty tham gia active ∩ nhân viên được cử vào workspace ∩ role active ∩ role có quyền ∩ permission scope `WORKSPACE` active ∩ **ceiling** ∩ bundle chứa quyền đang bật.

Bị tắt role, thu hồi permission, tắt bundle hoặc suspend membership thì JWT không cần đổi; request tiếp theo đã bị chặn.

##### TripAccessEvaluator — chuẩn bị cho Sprint 4

- `canManageTrip`: supplier-organized cần `COMPANY:supply_trip.manage` và organizer là pickup supplier; buyer pickup cần `COMPANY:pickup_trip.manage` và organizer khác pickup supplier.
- `canDispatchTrip`: quyền dispatch, công ty là carrier đúng chuyến, trạng thái được phép, award active đối với thuê ngoài; INTERNAL không cần award.
- `canDriveTrip`: quyền drive, đúng công ty carrier, đúng membership tài xế được phân công/chưa kết thúc, chuyến IN_TRANSIT, award thuê ngoài còn hiệu lực.
- `canViewTripForWorkspace`: quyền delivery.view tại workspace và chuyến có stop thuộc workspace.

Đây là evaluator, chưa phải API vận chuyển. Sprint 4 còn phải thực thi state transition, kiểm manifest và trả projection đúng workspace; evaluator không tự lọc response/GPS hay ẩn giá chuyến thay cho controller/service tương lai.

#### 9. Bước 6 — Công ty, nhân viên và bundle

##### Tạo công ty

`CompanyController.create` gọi `IdempotencyService`, rồi `CompanyService.create`. Cùng một transaction khóa user, kiểm tra chưa có membership với `left_at IS NULL`, tạo company, membership ACTIVE, role Company Owner và liên kết role. Membership SUSPENDED vẫn chiếm chỗ công ty hiện tại.

##### Gia nhập

Ứng viên gửi request PENDING. Người có `COMPANY:member.manage` duyệt. Approve khóa **user ứng viên trước khi kiểm tra/chèn membership**, sau đó khóa công ty và request. Hai công ty duyệt cùng người không thể tạo hai membership chưa rời. Từ chối request không cần ứng viên còn ACTIVE, để quản lý vẫn dọn được request cũ.

##### Thành viên

Suspend/reactivate không xóa lịch sử. Chủ công ty không được bị khóa qua luồng nhân viên. Khi nhân viên tự rời, membership thành LEFT, có `left_at`, các workspace memberships cùng membership công ty bị REVOKED. Chủ phải chuyển sở hữu trước khi rời; quy trình chuyển sở hữu vẫn thuộc Sprint 6.

##### Bundle

Chỉ có SUPPLY, TRANSPORT, DISTRIBUTION đã seed. Enable không tạo permission mới. Disable bị chặn khi:

- DISTRIBUTION: còn workspace sở hữu chưa ARCHIVED.
- SUPPLY: còn batch chưa nhận/từ chối/hủy, hoặc supply award active trên đơn chưa hoàn tất/hủy.
- TRANSPORT: còn chuyến công ty làm carrier chưa hoàn tất/hủy.

Đổi tên công ty ghi COMPANY_RENAMED vào outbox. Luồng tạo chuyến/award ở Sprint 3–4 phải tiếp tục tôn trọng các lock/guard bundle tương ứng; Sprint 1 chưa triển khai những lệnh nghiệp vụ đó.

#### 10. Bước 7 — Workspace, đối tác và nhân viên

1. Công ty bật DISTRIBUTION và người tạo có COMPANY:workspace.create.
2. Tạo workspace, company participation chủ sở hữu, ceiling đủ 10 quyền, membership người tạo, role Workspace Admin và gán role trong một transaction.
3. Một role có đủ 10 mã không đồng nghĩa cả 10 đều dùng được ngay: ví dụ mapping.request vẫn cần SUPPLY.
4. Đối tác gửi join request bằng COMPANY:workspace.join; workspace admin duyệt.
5. Host cấp ceiling; không tự cấp role cho mọi nhân viên đối tác.
6. Người có COMPANY:workspace.join của đối tác cử nhân viên ACTIVE của chính công ty mình và gán vai trò con.
7. Suspend/remove không được áp dụng cho company owner của workspace.
8. Remove chuyển LEFT, thu hồi nhân viên, xóa ceiling. Rejoin tái sử dụng participation cũ; không tự hồi sinh employee privileges cũ.
9. Khi bổ nhiệm lại một membership REVOKED, xóa role assignments cũ rồi mới ACTIVE, tránh phục hồi quyền ngoài dự tính.

Không thể thu hồi WORKSPACE:settings.manage trong ceiling của công ty sở hữu. Đổi tên workspace ghi WORKSPACE_RENAMED. Danh sách members hiện được giới hạn trong công ty của người gọi; host không dùng chức năng cử nhân viên để thao tác nhân viên đối tác.

#### 11. Bước 8 — Vai trò và chống leo quyền

- Company Role chỉ chứa COMPANY permissions active và người cấp đang có quyền đó, bao gồm điều kiện bundle. Không nhận SYSTEM/WORKSPACE permission.
- Workspace Role chỉ chứa WORKSPACE permissions active trong ceiling của công ty tại workspace.
- Gán role phải kiểm tra cả role và membership thuộc scope trên URL; không tin UUID do client gửi.
- Default Company Owner role không được sửa. Gán lại roles cho owner vẫn phải giữ role mặc định.
- Bật lại role INACTIVE cũng là cấp lại quyền: `RoleService.update` kiểm tra quyền đang lưu trước khi ACTIVE. Không cho lách bằng role đặc quyền từng được gán nhưng đang tắt.
- Thay ceiling không cần xóa toàn bộ role permission cũ: phép giao live khiến quyền bị thu hồi mất tác dụng ngay. Muốn cấp mới/gán/kích hoạt role vẫn phải qua kiểm tra hiện tại.

#### 12. Bước 9 — Idempotency, outbox và tính nhất quán

##### Idempotency

`@Idempotent` là nhãn tài liệu; controller gọi service tường minh, không có aspect ẩn. Header tùy chọn. Khi có key:

1. Lấy transaction advisory lock theo user + operation + key. Đang xử lý ở request khác → 409.
2. Canonical JSON sắp xếp key object; giữ thứ tự array. SHA-256 thành request_hash.
3. Cùng key khác hash → 409; cùng hash COMPLETED → trả đúng status/body cũ.
4. Hết 24h thì thay bản ghi cũ trong transaction hiện tại.
5. Lệnh nghiệp vụ và bản ghi COMPLETED commit cùng nhau. Thất bại thì rollback cả hai; không để bản ghi PROCESSING rơi rớt.
6. Không dùng cho endpoint trả token. Service từ chối lưu response có key password/token/secret.

##### Outbox

`OutboxService.enqueue` ghi envelope gồm eventId, eventType, schemaVersion, aggregateType, aggregateId, occurredAt và data cùng transaction nghiệp vụ.

Poller query PENDING đến hạn hoặc PROCESSING có lease hết hạn, `ORDER BY seq_id`, `LIMIT 1 FOR UPDATE SKIP LOCKED`. Mỗi query chỉ claim/khóa một bản ghi, đặt lease 30 giây rồi commit nhanh. Vòng lặp vẫn xử lý tối đa 50 bản ghi/lượt lịch, không khóa thừa các dòng dành cho worker khác.

Gửi Kafka với key aggregateId, chờ ack tối đa 10 giây rồi cập nhật PUBLISHED. Việc cập nhật có điều kiện lease để worker cũ không ghi đè worker đã nhận lại bản ghi. Lỗi tăng attempt_count, exponential backoff tối đa 300 giây; lần lỗi thứ 5 chuyển FAILED và lưu mã lỗi chung, không lưu raw exception chứa cấu hình.

Không dùng high-water cursor `seq_id > last_seen`. Sequence không chứng minh thứ tự commit. Outbox bảo đảm **at-least-once**, không exactly-once end-to-end; consumer tương lai phải deduplicate theo eventId và xử lý version theo aggregate khi cần. Consumer AI/GPS/cache invalidation chưa thuộc Sprint 1.

#### 13. Cấu hình cần biết

| Biến | Mặc định/quy tắc |
|---|---|
| APP_JWT_SECRET | Bắt buộc ≥32 byte UTF-8; không có fallback secret trong code |
| APP_JWT_ACCESS_TTL | PT15M |
| APP_JWT_REFRESH_TTL | PT168H; lớn hơn access TTL |
| APP_BOOTSTRAP_ADMIN_EMAIL | Rỗng: không tạo admin |
| APP_BOOTSTRAP_ADMIN_PASSWORD | Rỗng: không tạo admin |
| APP_OUTBOX_ENABLED | true |
| APP_OUTBOX_POLL_DELAY_MS | 1000 |
| SERVER_ADDRESS | 127.0.0.1 |

`.env` local đã có secret ngẫu nhiên, không được commit/in ra console. File `.env.example` chỉ chứa placeholder. Tài xế Android, FE và WebSocket/GPS nghiệp vụ vẫn là các sprint sau; không đổi bind LAN ở bước này.

#### 14. Cách tự chạy và đọc luồng trên Swagger

```powershell
# Terminal tại supply-trace-backend
./scripts/start-infra.ps1
./mvnw.cmd -B '-Dmaven.test.skip=true' package
./mvnw.cmd spring-boot:run
```

Kiểm tra cổng 8080 trước khi chạy nếu đã có app demo nền; chỉ dừng đúng tiến trình của dự án, không kill theo PID cũ mà chưa đối chiếu.

Mở http://localhost:8080/swagger-ui/index.html:

1. Identity/register tạo tài khoản, rồi Identity/login.
2. Dùng accessToken với nút Authorize (`Bearer`), không dùng refresh token làm access.
3. Companies/create; gọi Auth/me để lấy companyId và context.
4. Enable DISTRIBUTION rồi Workspaces/create.
5. Tạo tài khoản/công ty đối tác khác; gửi request vào workspace; quay lại host để duyệt và cấp ceiling.
6. Đối tác cử nhân viên, tạo role, đặt permissions rồi gán role cho nhân viên.
7. Thu hồi permission/ceiling và thử lại bằng chính JWT cũ để quan sát 403.
8. Đổi tên công ty/workspace; xem outbox_events chuyển PUBLISHED sau Kafka ack.
9. Refresh một lần rồi gửi lại token refresh cũ để quan sát reuse detection.

#### 15. Kiểm chứng và các giới hạn

Bằng chứng kiểm chứng được ghi ở phần 18 bên dưới. Các lần build dùng `-Dmaven.test.skip=true`, không chạy test và không tuyên bố test pass.

Đã quan sát qua API thật: đăng ký 201; login/me; rotation vô hiệu access cũ; company/workspace creation và replay; key mismatch 409; workspace thiếu bundle 403; disable bundle còn workspace 422; join/approve; role grants trong ceiling; vượt ceiling 403; permission revoke tác động ngay; owner leave 422; refresh reuse và access family 401; logout và header giả không qua được auth. Outbox đã PUBLISHED trên Kafka và audit đã được ghi trong DB.

Đây là local single-node, không phải chứng nhận production readiness. Chưa đo chịu tải, chưa kiểm chứng failover/crash end-to-end, chưa có auth rate limiting, email verification/password recovery, ownership transfer, file/QR business APIs, AI/GPS consumers hoặc nghiệp vụ WebSocket. Không tuyên bố các phần đó đã hoàn thành trong Sprint 1.

#### 16. Tài liệu chính thức đối chiếu

- [Spring Framework 7.0: ProblemDetail](https://docs.spring.io/spring-framework/reference/7.0/web/webmvc/mvc-ann-rest-exceptions.html)
- [Spring Security 7.0: Resource Server JWT](https://docs.spring.io/spring-security/reference/7.0/servlet/oauth2/resource-server/jwt.html)
- [Spring Data JPA: Locking](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html)

#### 17. Ý nghĩa từng file Java

Đường dẫn dưới đây tính từ `src/main/java/com/supplytrace/`.
| File | Ý nghĩa |
|---|---|
| [config/AuthProperties.java](../src/main/java/com/supplytrace/config/AuthProperties.java) | Bind biến môi trường auth thành cấu hình có kiểu; từ chối secret quá ngắn hoặc TTL sai. |
| [config/KafkaHealthConfiguration.java](../src/main/java/com/supplytrace/config/KafkaHealthConfiguration.java) | Nền Sprint 0: healthcheck broker Kafka. |
| [config/OpenApiConfiguration.java](../src/main/java/com/supplytrace/config/OpenApiConfiguration.java) | Tên API, phiên bản và bearerAuth dùng trên Swagger. |
| [config/SchedulingConfiguration.java](../src/main/java/com/supplytrace/config/SchedulingConfiguration.java) | Bật @Scheduled để OutboxPoller được chạy theo lịch. |
| [config/SecurityConfiguration.java](../src/main/java/com/supplytrace/config/SecurityConfiguration.java) | Cấu hình BCrypt, encoder/decoder JWT, URL public, method security và thứ tự session filter. |
| [config/StorageConfiguration.java](../src/main/java/com/supplytrace/config/StorageConfiguration.java) | Nền Sprint 0: client/presigner MinIO hoặc Cloudflare R2 và storage health. |
| [geo/ProvinceIndex.java](../src/main/java/com/supplytrace/geo/ProvinceIndex.java) | Nền Sprint 0: nạp/index polygon lịch sử để lookup tỉnh/thành từ GPS; chưa có API GPS nghiệp vụ. |
| [modules/access/api/AccessController.java](../src/main/java/com/supplytrace/modules/access/api/AccessController.java) | HTTP danh mục permission active để client cấu hình role; không tạo permission mới. |
| [modules/access/api/CompanyRoleController.java](../src/main/java/com/supplytrace/modules/access/api/CompanyRoleController.java) | HTTP role và gán role công ty; yêu cầu COMPANY:role.manage. |
| [modules/access/api/RoleDtos.java](../src/main/java/com/supplytrace/modules/access/api/RoleDtos.java) | Record create/update/permissions/assignment/view cho role của công ty/workspace. |
| [modules/access/api/WorkspaceRoleController.java](../src/main/java/com/supplytrace/modules/access/api/WorkspaceRoleController.java) | HTTP role con trong workspace; chỉ quản lý phần công ty mình. |
| [modules/access/application/ActorProfileService.java](../src/main/java/com/supplytrace/modules/access/application/ActorProfileService.java) | Đọc context role, company, bundle và workspace để ghép response /auth/me. |
| [modules/access/application/AdminRoleService.java](../src/main/java/com/supplytrace/modules/access/application/AdminRoleService.java) | Application API gán SYSTEM_ADMIN cho user bootstrap mới trong transaction hiện tại. |
| [modules/access/application/AuthorizationService.java](../src/main/java/com/supplytrace/modules/access/application/AuthorizationService.java) | Bean @authz; API kiểm canSystem/canCompany/canWorkspace và scope hiện tại. |
| [modules/access/application/PermissionCatalogService.java](../src/main/java/com/supplytrace/modules/access/application/PermissionCatalogService.java) | Application API đọc/kiểm permission catalog để module khác không inject access repository. |
| [modules/access/application/RoleService.java](../src/main/java/com/supplytrace/modules/access/application/RoleService.java) | CRUD role, gán quyền/role, bảo vệ role owner và kiểm anti-escalation kể cả kích hoạt lại. |
| [modules/access/application/TripAccessEvaluator.java](../src/main/java/com/supplytrace/modules/access/application/TripAccessEvaluator.java) | Khung RBAC + quan hệ/state cho manage/dispatch/drive/view Trip ở Sprint 4. |
| [modules/access/domain/CompanyActor.java](../src/main/java/com/supplytrace/modules/access/domain/CompanyActor.java) | Record companyId/membershipId/owner của membership công ty đang active. |
| [modules/access/domain/CompanyRole.java](../src/main/java/com/supplytrace/modules/access/domain/CompanyRole.java) | JPA Entity company_roles, có companyId và cờ role owner mặc định. |
| [modules/access/domain/Role.java](../src/main/java/com/supplytrace/modules/access/domain/Role.java) | MappedSuperclass chứa id/name/status/createdBy chung của CompanyRole và WorkspaceRole. |
| [modules/access/domain/RoleStatus.java](../src/main/java/com/supplytrace/modules/access/domain/RoleStatus.java) | Enum ACTIVE/INACTIVE cho role. |
| [modules/access/domain/SystemRole.java](../src/main/java/com/supplytrace/modules/access/domain/SystemRole.java) | JPA Entity system_roles đã seed; không tự tạo permission từ client. |
| [modules/access/domain/WorkspaceRole.java](../src/main/java/com/supplytrace/modules/access/domain/WorkspaceRole.java) | JPA Entity workspace_roles, ràng buộc vào đúng workspaceCompanyId. |
| [modules/access/infrastructure/AccessQueryRepository.java](../src/main/java/com/supplytrace/modules/access/infrastructure/AccessQueryRepository.java) | Các SQL EXISTS live cho 3 scope và quan hệ Trip; nơi đọc xuyên module tập trung. |
| [modules/access/infrastructure/CompanyRoleRepository.java](../src/main/java/com/supplytrace/modules/access/infrastructure/CompanyRoleRepository.java) | JPA repository CompanyRole trong module access. |
| [modules/access/infrastructure/RoleOperationsRepository.java](../src/main/java/com/supplytrace/modules/access/infrastructure/RoleOperationsRepository.java) | SQL permissions/assignments, kiểm scope member và đọc role list theo trang. |
| [modules/access/infrastructure/SystemRoleRepository.java](../src/main/java/com/supplytrace/modules/access/infrastructure/SystemRoleRepository.java) | Repository gán system role bootstrap, ON CONFLICT tránh gán trùng. |
| [modules/access/infrastructure/WorkspaceRoleRepository.java](../src/main/java/com/supplytrace/modules/access/infrastructure/WorkspaceRoleRepository.java) | JPA repository WorkspaceRole trong module access. |
| [modules/company/api/CompanyController.java](../src/main/java/com/supplytrace/modules/company/api/CompanyController.java) | HTTP công ty, join requests, members, bundle; áp dụng @PreAuthorize. |
| [modules/company/api/CompanyDtos.java](../src/main/java/com/supplytrace/modules/company/api/CompanyDtos.java) | Record create/update/join/view của công ty; giới hạn và chuẩn hóa dữ liệu. |
| [modules/company/application/CompanyService.java](../src/main/java/com/supplytrace/modules/company/application/CompanyService.java) | Transaction vòng đời công ty, owner guards, nhân viên/bundle và sự kiện đổi tên. |
| [modules/company/domain/Company.java](../src/main/java/com/supplytrace/modules/company/domain/Company.java) | JPA aggregate công ty: chủ sở hữu, tên, mã số thuế, trạng thái và version. |
| [modules/company/domain/CompanyStatus.java](../src/main/java/com/supplytrace/modules/company/domain/CompanyStatus.java) | Enum ACTIVE/SUSPENDED/ARCHIVED của công ty. |
| [modules/company/infrastructure/CompanyOperationsRepository.java](../src/main/java/com/supplytrace/modules/company/infrastructure/CompanyOperationsRepository.java) | SQL có tham số cho memberships, join requests, default role, bundle guards và danh sách. |
| [modules/company/infrastructure/CompanyRepository.java](../src/main/java/com/supplytrace/modules/company/infrastructure/CompanyRepository.java) | JPA CRUD và khóa aggregate company. |
| [modules/identity/api/AuthController.java](../src/main/java/com/supplytrace/modules/identity/api/AuthController.java) | HTTP register/login/refresh/logout/me; chỉ trả DTO/profile, không trả Entity. |
| [modules/identity/api/AuthDtos.java](../src/main/java/com/supplytrace/modules/identity/api/AuthDtos.java) | Các record đầu vào/đầu ra identity và validation; chuẩn hóa email trước xử lý. |
| [modules/identity/application/AuthService.java](../src/main/java/com/supplytrace/modules/identity/application/AuthService.java) | Nghiệp vụ login, refresh rotation/reuse, logout và hồ sơ tài khoản. |
| [modules/identity/application/CurrentActorProvider.java](../src/main/java/com/supplytrace/modules/identity/application/CurrentActorProvider.java) | Lấy ActorPrincipal đã xác minh từ SecurityContext; không đọc header tự khai. |
| [modules/identity/application/IdentityService.java](../src/main/java/com/supplytrace/modules/identity/application/IdentityService.java) | Đăng ký tài khoản, BCrypt, kiểm trùng và cung cấp API khóa active user cho module khác. |
| [modules/identity/application/SystemAdminBootstrapRunner.java](../src/main/java/com/supplytrace/modules/identity/application/SystemAdminBootstrapRunner.java) | Khởi tạo admin theo env nếu chưa có email; không ghi đè/nâng quyền tài khoản cũ. |
| [modules/identity/application/TokenService.java](../src/main/java/com/supplytrace/modules/identity/application/TokenService.java) | Sinh refresh ngẫu nhiên, SHA-256 hash và ký access JWT bằng Nimbus. |
| [modules/identity/domain/ActorPrincipal.java](../src/main/java/com/supplytrace/modules/identity/domain/ActorPrincipal.java) | Record userId/sessionId/email sau khi JWT và session đã được xác minh. |
| [modules/identity/domain/AuthSession.java](../src/main/java/com/supplytrace/modules/identity/domain/AuthSession.java) | JPA Entity auth_sessions; family, hash, expiry và quan hệ thay thế khi rotation. |
| [modules/identity/domain/User.java](../src/main/java/com/supplytrace/modules/identity/domain/User.java) | JPA Entity users; chứa password hash bên trong domain, không đưa trực tiếp ra API. |
| [modules/identity/domain/UserStatus.java](../src/main/java/com/supplytrace/modules/identity/domain/UserStatus.java) | Enum ACTIVE/SUSPENDED/DISABLED của tài khoản. |
| [modules/identity/infrastructure/AuthSessionRepository.java](../src/main/java/com/supplytrace/modules/identity/infrastructure/AuthSessionRepository.java) | Khóa session theo hash, kiểm phiên live và thu hồi family/toàn user. |
| [modules/identity/infrastructure/SessionValidationFilter.java](../src/main/java/com/supplytrace/modules/identity/infrastructure/SessionValidationFilter.java) | Kiểm trạng thái user/session sau JWT, đặt principal đã xác minh. |
| [modules/identity/infrastructure/UserRepository.java](../src/main/java/com/supplytrace/modules/identity/infrastructure/UserRepository.java) | Đọc email chuẩn hóa, lưu user, khóa user bằng JPA pessimistic lock. |
| [modules/workspace/api/WorkspaceController.java](../src/main/java/com/supplytrace/modules/workspace/api/WorkspaceController.java) | HTTP workspace, partner requests, ceiling và bổ nhiệm nhân viên. |
| [modules/workspace/api/WorkspaceDtos.java](../src/main/java/com/supplytrace/modules/workspace/api/WorkspaceDtos.java) | Record create/update/join/assign/permissions/view của workspace. |
| [modules/workspace/application/WorkspaceService.java](../src/main/java/com/supplytrace/modules/workspace/application/WorkspaceService.java) | Transaction tạo workspace, duyệt đối tác, ceiling, nhân viên và sự kiện đổi tên. |
| [modules/workspace/domain/Workspace.java](../src/main/java/com/supplytrace/modules/workspace/domain/Workspace.java) | JPA aggregate workspace: công ty sở hữu, tên, trạng thái, người tạo và version. |
| [modules/workspace/domain/WorkspaceStatus.java](../src/main/java/com/supplytrace/modules/workspace/domain/WorkspaceStatus.java) | Enum ACTIVE/CLOSING/ARCHIVED của workspace. |
| [modules/workspace/infrastructure/WorkspaceOperationsRepository.java](../src/main/java/com/supplytrace/modules/workspace/infrastructure/WorkspaceOperationsRepository.java) | SQL cho participation, ceiling, roles/members ban đầu, join/rejoin và phân trang. |
| [modules/workspace/infrastructure/WorkspaceRepository.java](../src/main/java/com/supplytrace/modules/workspace/infrastructure/WorkspaceRepository.java) | JPA CRUD và khóa aggregate workspace. |
| [shared/ApiExceptionHandler.java](../src/main/java/com/supplytrace/shared/ApiExceptionHandler.java) | Bắt lỗi controller/service, ánh xạ HTTP status và ProblemDetail không lộ chi tiết nội bộ. |
| [shared/audit/AuditLog.java](../src/main/java/com/supplytrace/shared/audit/AuditLog.java) | JPA Entity của audit_logs; lưu actor, scope, hành động, JSON đã lọc và correlation ID. |
| [shared/audit/AuditLogRepository.java](../src/main/java/com/supplytrace/shared/audit/AuditLogRepository.java) | JPA repository lưu audit. |
| [shared/audit/AuditLogService.java](../src/main/java/com/supplytrace/shared/audit/AuditLogService.java) | Lọc dữ liệu audit và ghi bắt buộc trong transaction nghiệp vụ. |
| [shared/exception/BusinessRuleException.java](../src/main/java/com/supplytrace/shared/exception/BusinessRuleException.java) | Chuyên biệt DomainException cho 422. |
| [shared/exception/ConflictException.java](../src/main/java/com/supplytrace/shared/exception/ConflictException.java) | Chuyên biệt DomainException cho 409. |
| [shared/exception/DomainException.java](../src/main/java/com/supplytrace/shared/exception/DomainException.java) | Lỗi nghiệp vụ có HTTP status và thông báo an toàn để công khai. |
| [shared/exception/ResourceNotFoundException.java](../src/main/java/com/supplytrace/shared/exception/ResourceNotFoundException.java) | Chuyên biệt DomainException cho 404. |
| [shared/idempotency/IdempotencyRequest.java](../src/main/java/com/supplytrace/shared/idempotency/IdempotencyRequest.java) | JPA Entity lưu hash request, trạng thái, response cũ và thời hạn 24h. |
| [shared/idempotency/IdempotencyRequestRepository.java](../src/main/java/com/supplytrace/shared/idempotency/IdempotencyRequestRepository.java) | Tìm bản ghi theo user/operation/key và lấy transaction advisory lock. |
| [shared/idempotency/IdempotencyService.java](../src/main/java/com/supplytrace/shared/idempotency/IdempotencyService.java) | Canonical/hash payload, xử lý replay/xung đột, bọc lệnh ghi và lưu response. |
| [shared/idempotency/Idempotent.java](../src/main/java/com/supplytrace/shared/idempotency/Idempotent.java) | Annotation đánh dấu endpoint idempotent; service được gọi tường minh, không có AOP. |
| [shared/outbox/OutboxEvent.java](../src/main/java/com/supplytrace/shared/outbox/OutboxEvent.java) | JPA Entity lưu envelope sự kiện, trạng thái và thông tin retry/lease. |
| [shared/outbox/OutboxEventRepository.java](../src/main/java/com/supplytrace/shared/outbox/OutboxEventRepository.java) | JPA repository thêm sự kiện outbox vào transaction hiện tại. |
| [shared/outbox/OutboxPoller.java](../src/main/java/com/supplytrace/shared/outbox/OutboxPoller.java) | Claim SQL có SKIP LOCKED, gửi Kafka chờ ack, quản lý lease/retry/FAILED. |
| [shared/outbox/OutboxService.java](../src/main/java/com/supplytrace/shared/outbox/OutboxService.java) | Tạo eventId/envelope và enqueue cùng transaction nghiệp vụ. |
| [shared/web/CorrelationIdFilter.java](../src/main/java/com/supplytrace/shared/web/CorrelationIdFilter.java) | Gắn correlation ID hợp lệ vào MDC/header, dọn MDC khi request kết thúc. |
| [shared/web/PageResponse.java](../src/main/java/com/supplytrace/shared/web/PageResponse.java) | Record chung chứa dữ liệu và metadata phân trang. |
| [shared/web/SecurityProblemWriter.java](../src/main/java/com/supplytrace/shared/web/SecurityProblemWriter.java) | Ghi JSON 401/403 trong security filter, trước tầng controller. |
| [SupplyTraceBackendApplication.java](../src/main/java/com/supplytrace/SupplyTraceBackendApplication.java) | Điểm vào main: khởi động Spring Boot, quét component trong com.supplytrace. |

#### 18. Kết quả bàn giao ngày 11/12/2026

##### Build và runtime

- Maven `package` với `-Dmaven.test.skip=true`: BUILD SUCCESS. Không chạy test.
- Backend đóng gói chạy ở `127.0.0.1:8080`, health **UP**.
- Đã chạy `./mvnw.cmd spring-boot:run` từ thư mục tên tiếng Việt với tham số đổi sang 8081 để tránh đụng backend 8080; khởi động thành công, health **UP**. Tiến trình 8081 dùng kiểm chứng đã dừng, không để hai backend demo chạy song song.
- Swagger UI HTTP 200; OpenAPI có **37 paths, 44 operations**, các nhóm **Identity, Companies, Workspaces, Roles, Access**, có bearerAuth. Register/login/refresh có security rỗng vì là endpoint public.
- Hibernate đã validate các Entity mới trên schema hiện có; Flyway V1/V2/V3 thành công. Checksum ba migration không thay đổi.
- Đã format code Java mới/chỉnh sửa để dễ đọc; không thêm thư viện runtime mới vào POM.

##### Các kết quả API đã quan sát

| Nhóm | Kết quả thực tế |
|---|---|
| Đăng ký/login/me | Register 201, me 200; có correlation header |
| Rotation | Refresh 200; access cũ sau rotation 401 |
| Reuse detection | Refresh cũ 401; access của session mới cùng family cũng 401 |
| Logout | Logout 204; access sau logout 401 |
| Header giả/JWT sai | Không dùng được X-User-Id thay JWT; token sai trả 401 |
| Idempotency | Create 201; replay 201 và cùng ID; cùng key đổi payload 409 |
| Workspace thiếu bundle | Tạo workspace khi chưa DISTRIBUTION trả 403 |
| Bundle owner guard | Tắt DISTRIBUTION khi còn workspace trả 422 |
| Join/approve | Công ty và workspace nhận request 201, approve 204 |
| Hai công ty duyệt một user đồng thời | Một request 204, request còn lại 409 |
| Cross-company access | Đọc công ty khác 403 |
| Role company | Tạo 201, đặt/gán quyền 204; quyền SYSTEM đưa vào company role bị 422 |
| Live permission revoke | Cùng JWT: sửa profile 200 trước thu hồi, 403 sau thu hồi |
| Kích hoạt role để leo quyền | Manager chỉ có role.manage không bật lại được role profile.manage: 403; owner hợp lệ bật được: 200 |
| Bảo vệ owner | Sửa role owner, gỡ role mặc định khỏi owner hoặc owner tự rời đều 422 |
| Ceiling | Cấp trong ceiling 204; vượt ceiling 403; cùng JWT sửa workspace 200 rồi 403 sau thu hồi ceiling |
| Bundle live | Tắt bundle của đối tác 204; cùng JWT bị 403; bật lại bundle thì thao tác hợp lệ trở lại 200 |
| Remove/rejoin | Remove 204; mất quyền 403; rejoin dùng đúng participation ID cũ và không khôi phục quyền cũ |
| Employee lifecycle | Suspend/reactivate 204; suspended bị 403; leave 204 và workspace access sau leave 403 |

##### PostgreSQL/Kafka

- Đã quan sát audit được ghi, không có key password trong các details của bộ dữ liệu kiểm chứng.
- Outbox có **10 sự kiện PUBLISHED** tại thời điểm kiểm chứng; topic domain.events có offsets cuối **0:4, 1:3, 2:3**.
- Kafka console consumer đọc được envelope COMPANY_RENAMED có eventId, aggregateId, schemaVersion và data đúng. Lần đọc bằng consumer group timeout 5 giây chưa nhận được message; kiểm tra lại bằng partition cụ thể xác nhận message có trên broker.
- Không lưu credential/token của các tài khoản demo vào tài liệu hoặc log. Bản ghi demo đã tạo được giữ trong DB local; người dùng có thể tự đăng ký tài khoản mới qua Swagger để thực hành.

##### Rà soát độc lập và thay đổi công cụ Windows

Reviewer độc lập đã rà identity/session, authorization, company/workspace, role, idempotency/outbox. Điểm quan trọng được phát hiện là bật lại role có thể cấp quyền vượt quyền hiện có; đã sửa, rà lại và gọi API xác nhận bị chặn. Khung Trip được ràng buộc đúng loại organizer và award thuê ngoài.

`mvnw.cmd` có thêm PUSHD tới `%~sdp0` (đường dẫn ngắn Windows), CALL Maven rồi POPD và giữ exit code. Nguyên nhân: Spring Boot Maven plugin dùng native charset Cp1252 cho classpath argument file trên máy này; một số ký tự tiếng Việt không biểu diễn được. Thay đổi chỉ điều chỉnh working directory của tiến trình wrapper, không di chuyển/đổi tên project, không đổi Java/Maven/Spring Boot version. Windows máy khác không có short-name alias và vẫn dùng native charset không phù hợp có thể cần chạy JAR hoặc dùng đường dẫn project tương thích; không thay cấu hình locale toàn máy.

Không push, merge hoặc tạo triển khai bên ngoài. Các phần chưa thuộc Sprint 1 được liệt kê ở mục 15, không diễn giải khung evaluator/dependency thành tính năng nghiệp vụ đã chạy.

#### 19. Chuẩn hóa constructor bằng Lombok — 14/12/2026

- Đổi 23 constructor chỉ gán dependency thành `@RequiredArgsConstructor`, giữ các field dependency `private final` và constructor injection của Spring; không dùng field injection.
- `IdentityService`, `TokenService`, `SystemAdminBootstrapRunner` đã dùng annotation đúng nên giữ nguyên.
- `AuthService` giữ constructor tường minh vì phải tạo `dummyHash` bằng `passwords.encode(UUID.randomUUID().toString())`. `dummyHash` là trạng thái tính toán, không phải bean `String`. Nếu dùng RequiredArgsConstructor cho field này chưa được gán, Spring sẽ tìm bean String và khởi động thất bại.
- `OutboxPoller` giữ constructor vì tạo `TransactionTemplate` từ `PlatformTransactionManager`, không chỉ gán dependency.
- Giữ constructor nghiệp vụ của các Entity, constructor gọi `super(...)` của role/exception, constructor private của lớp nhóm DTO và compact constructor có validation/normalization của record.
- `TokenService.random` được khởi tạo ngay tại khai báo field, nên Lombok không đưa nó vào constructor. Constructor được sinh vẫn chỉ nhận JwtEncoder và AuthProperties.
- Không thêm dependency, đổi API, quyền, transaction hay schema. Không sửa test. Kiểm chứng bằng Maven build bỏ qua test và kiểm tra constructor đã biên dịch.


</details>

## Phụ lục B. Yêu cầu Sprint 1 gốc

<details>
<summary>Mở nội dung yêu cầu đã dùng để triển khai</summary>

Phần này lưu nguyên nội dung yêu cầu đầu vào để đối chiếu, không thay thế bảng task/commit ở đầu tài liệu.

Điều chỉnh được chốt sau bản yêu cầu gốc: query claim outbox dùng `LIMIT 1`, còn vòng poll vẫn tối đa 50 sự kiện; `revokeFamily` chỉ cập nhật session có `revoked_at IS NULL`, giữ lịch sử ROTATED/LOGOUT. Vì vậy `LIMIT 50` và cách mô tả thu hồi trong bản gốc bên dưới chỉ là nội dung lịch sử.

```text
- Project: D:\Đh năm cuối\Đồ án\DATN\supply-trace-backend (tuyệt đối không chạm vào blockchain/ và organic-traceability-backend/).
- Stack hiện tại: Java 21, Spring Boot 4.0.10, Maven Wrapper ./mvnw.cmd, PostgreSQL + Flyway (V1, V2, V3 đã khóa — cấm sửa các file migration cũ; nếu cần bổ sung cột/index thì tạo V4__...), Hibernate ddl-auto: validate, open-in-view: false, Jackson 3 (tools.jackson.databind.*, annotation vẫn ở com.fasterxml.jackson.annotation.*), springdoc 3.0.3, Nimbus JOSE/JWT (có sẵn trong spring-boot-starter-oauth2-resource-server).
- Tài liệu nguồn nghiệp vụ: ../DESIGN_MASTER_PLAN_V2.md.
Giữ nguyên config/, geo/, shared/ApiExceptionHandler.java từ Sprint 0 và mở rộng đúng cấu trúc sau dưới src/main/java/com/supplytrace/:
text
com.supplytrace/
├── config/
│   ├── SecurityConfiguration.java          (cập nhật: JWT Resource Server + @EnableMethodSecurity + disable CSRF)
│   ├── AuthProperties.java                 (JWT secret/TTL, Bootstrap Admin env)
│   └── SchedulingConfiguration.java        (@EnableScheduling cho OutboxPoller)
├── shared/
│   ├── ApiExceptionHandler.java            (mở rộng map DomainException, 401/403/404/409/422 ProblemDetail)
│   ├── web/
│   │   ├── CorrelationIdFilter.java        (X-Correlation-Id vào MDC + response header)
│   │   └── PageResponse.java               (wrapper phân trang chuẩn)
│   ├── exception/
│   │   ├── DomainException.java
│   │   ├── ResourceNotFoundException.java
│   │   ├── ConflictException.java
│   │   └── BusinessRuleException.java
│   ├── audit/                              (AuditLog entity, repository, AuditLogService)
│   ├── idempotency/                        (IdempotencyRequest entity, repository, @Idempotent, IdempotencyService)
│   └── outbox/                             (OutboxEvent entity, repository, OutboxService, OutboxPoller)
└── modules/
    ├── identity/                           (api/, application/, domain/, infrastructure/)
    ├── company/                            (api/, application/, domain/, infrastructure/)
    ├── workspace/                          (api/, application/, domain/, infrastructure/)
    └── access/                             (api/, application/, domain/, infrastructure/)
Quy tắc kiến trúc:
- Mỗi module gồm đúng 4 tầng: api (Controller + Java record DTOs), application (Service + @Transactional), domain (JPA Entities + Enums), infrastructure (Repositories).
- Không trả JPA Entity trực tiếp ra REST API.
- Không inject Repository chéo giữa các module nghiệp vụ (ngoại lệ duy nhất: access/infrastructure/AccessQueryRepository đọc Native SQL tập trung để kiểm tra quyền).
- Cấu hình (application.yaml & .env.example):      
  - APP_JWT_SECRET (khóa HS256 >= 32 bytes; không hardcode mật khẩu/secret thật trong repo).
  - APP_JWT_ACCESS_TTL=PT15M, APP_JWT_REFRESH_TTL=PT168H (7 ngày).
  - APP_BOOTSTRAP_ADMIN_EMAIL, APP_BOOTSTRAP_ADMIN_PASSWORD (mặc định rỗng; chỉ tạo tài khoản khi được cấu hình).
  - APP_OUTBOX_ENABLED=true, APP_OUTBOX_POLL_DELAY_MS=1000.
- SecurityConfiguration:      
  - Bật @EnableMethodSecurity.
  - Tắt CSRF (.csrf(AbstractHttpConfigurer::disable)) do dùng stateless Authorization: Bearer <JWT>.
  - permitAll(): GET /v3/api-docs/**, /swagger-ui/**, /swagger-ui.html, /actuator/health, /actuator/health/**, và POST /api/v1/auth/register, POST /api/v1/auth/login, POST /api/v1/auth/refresh.
  - Tất cả endpoint còn lại: .authenticated().
  - Trả chuẩn RFC 7807 application/problem+json cho cả 401 Unauthorized và 403 Forbidden, không lộ stack trace hay thông tin nhạy cảm.
- Thu hồi phiên tức thì (SessionValidationFilter):      
  - Chạy sau khi JWT được xác minh chữ ký và hạn; đọc sub (userId) và sid (sessionId) từ JWT → kiểm tra DB users.status = 'ACTIVE' và auth_sessions.revoked_at IS NULL và expires_at > CURRENT_TIMESTAMP. Không thỏa mãn → trả 401.
- CurrentActorProvider:      
  - Lấy ActorPrincipal(userId, sessionId, email) duy nhất từ SecurityContextHolder. Tuyệt đối không đọc danh tính từ bất kỳ HTTP header tự khai nào.
- Password: Dùng BCryptPasswordEncoder(12).
- Endpoints:      
  - POST /api/v1/auth/register: Chuẩn hóa email.trim().toLowerCase(), tạo user ACTIVE. Trùng email (không phân biệt hoa/thường) → 409.
  - POST /api/v1/auth/login: Xác thực mật khẩu + status == 'ACTIVE', tạo auth_sessions với family_id mới, sinh refresh token ngẫu nhiên 256-bit (chỉ lưu SHA-256 hex vào refresh_token_hash), ký Access JWT (sub, sid, email), ghi audit_logs.
  - POST /api/v1/auth/refresh: Lock pessimistic (SELECT ... FOR UPDATE) dòng auth_sessions theo refresh_token_hash:      
    - Nếu revoked_at IS NOT NULL hoặc replaced_by_session_id IS NOT NULL → Reuse Detection: thu hồi toàn bộ phiên cùng family_id (revocation_reason = 'REUSE_DETECTED'), ghi audit_logs, trả 401.
    - Nếu hợp lệ & chưa hết hạn → tạo session mới cùng family_id, cập nhật session cũ (replaced_by_session_id = newId, revoked_at = now(), revocation_reason = 'ROTATED'), trả cặp token mới.
  - POST /api/v1/auth/logout: Thu hồi phiên hiện tại (LOGOUT); hỗ trợ flag allDevices=true thu hồi toàn bộ phiên của user.
  - GET /api/v1/auth/me: Trả hồ sơ user, systemRoles, công ty hiện tại (nếu có), các gói quyền công ty đang bật, và danh sách workspace đang tham gia.
- SystemAdminBootstrapRunner: ApplicationRunner idempotent; nếu biến môi trường bootstrap có giá trị và email chưa tồn tại thì tạo user + gán role SYSTEM_ADMIN vào user_system_roles (không ghi đè nếu đã tồn tại).
- AuditLogService: Ghi audit_logs trong cùng transaction nghiệp vụ, gắn correlation_id từ CorrelationIdFilter (MDC), tự lọc bỏ các key nhạy cảm (password, token, secret).
- IdempotencyService:      
  - Nhận header Idempotency-Key (áp dụng trước cho các lệnh ghi quan trọng như tạo công ty, tạo workspace và sẵn sàng dùng lại ở Sprint 3–4).
  - Lưu request_hash = SHA-256(canonicalPayload) vào idempotency_requests (expires_at = now() + 24h, unique (user_id, operation, idempotency_key)):      
    - Trùng key + khác request_hash → 409 Conflict.
    - Trùng key + cùng hash + COMPLETED → trả lại đúng response_status và response_body cũ (đã lọc không lưu token/secret).
    - Trùng key + cùng hash + PROCESSING → 409 Conflict.
- OutboxService & OutboxPoller:      
  - OutboxService.enqueue(aggregateType, aggregateId, topic, eventType, payload) ghi vào outbox_events trong cùng ACID transaction nghiệp vụ.
  - OutboxPoller chạy theo @Scheduled (bật/tắt bằng app.outbox.enabled):      
    - Không dùng high-water cursor theo seq_id. Query bắt buộc:   
      sql
      SELECT * FROM outbox_events
      WHERE (status = 'PENDING' AND available_at <= CURRENT_TIMESTAMP)
      OR (status = 'PROCESSING' AND locked_until < CURRENT_TIMESTAMP)
      ORDER BY seq_id ASC
      LIMIT 50
      FOR UPDATE SKIP LOCKED
    - Cập nhật PROCESSING + locked_until = now() + 30s → gửi KafkaTemplate.send(topic, aggregateId.toString(), payload) chờ broker ack → cập nhật PUBLISHED + published_at = now(). Lỗi thì tăng attempt_count, exponential backoff available_at, quá 5 lần đánh dấu FAILED + last_error_code.
- Endpoints:      
  - POST /api/v1/companies (Authenticated, hỗ trợ Idempotency-Key):      
    - Lock pessimistic trên bản ghi users của người gọi → kiểm tra chưa có company_memberships với left_at IS NULL → trong 1 transaction tạo companies (owner_user_id = actor), tạo company_memberships(ACTIVE), tạo company_roles("Company Owner", is_system_default = true) kèm 8 quyền chung COMPANY:*, gán company_member_roles, ghi audit_logs.
  - GET /api/v1/companies/{companyId} (Member ACTIVE của công ty) & PATCH /api/v1/companies/{companyId} (COMPANY:profile.manage):      
    - Khi đổi name, ghi outbox_events(topic="domain.events", eventType="COMPANY_RENAMED") (phục vụ xóa cache Public QR sau này).
  - POST /api/v1/companies/{companyId}/join-requests (User chưa thuộc công ty nào) & GET /api/v1/companies/{companyId}/join-requests (COMPANY:member.manage).
  - POST /api/v1/companies/{companyId}/join-requests/{requestId}/approve (COMPANY:member.manage):      
    - Bắt buộc lock SELECT ... FOR UPDATE trên dòng users của ứng viên trước khi kiểm tra left_at IS NULL và chèn company_memberships(ACTIVE) để chặn 2 công ty duyệt cùng 1 người đồng thời; cập nhật APPROVED, ghi audit_logs & outbox_events.
  - POST /api/v1/companies/{companyId}/join-requests/{requestId}/reject (COMPANY:member.manage).
  - GET /api/v1/companies/{companyId}/members, POST .../members/{membershipId}/suspend, POST .../members/{membershipId}/reactivate (COMPANY:member.manage), POST /api/v1/companies/{companyId}/leave (nhân viên tự rời).      
    - Owner Guard: Cấm khóa hoặc ép rời owner_user_id; chủ sở hữu không được rời công ty khi chưa chuyển sở hữu. Khi nhân viên LEFT, đồng thời thu hồi các workspace_memberships của người đó (REVOKED).
  - GET /api/v1/companies/{companyId}/bundles, POST .../bundles/{bundleCode}/enable, POST .../bundles/{bundleCode}/disable (COMPANY:bundle.manage):      
    - Chỉ chấp nhận 3 mã đã seed (SUPPLY, TRANSPORT, DISTRIBUTION).
    - Disable Guard: Cấm tắt DISTRIBUTION khi còn workspaces có status <> 'ARCHIVED'; cấm tắt SUPPLY khi còn supply_orders/batches chưa COMPLETED/RECEIVED/REJECTED_ON_DELIVERY/CANCELLED; cấm tắt TRANSPORT khi còn trips công ty làm carrier_company_id chưa COMPLETED/CANCELLED.
- Endpoints:      
  - POST /api/v1/workspaces (COMPANY:workspace.create — yêu cầu công ty đang bật gói DISTRIBUTION, hỗ trợ Idempotency-Key):      
    - Trong 1 transaction: tạo workspaces (owner_company_id = actorCompany), tạo workspace_companies(ACTIVE) cho công ty sở hữu, cấp đủ 10 quyền WORKSPACE:* vào workspace_company_permissions, tạo workspace_memberships(ACTIVE) cho người tạo, tạo workspace_roles("Workspace Admin") kèm đủ 10 quyền và gán vào workspace_member_roles, ghi audit_logs.
  - GET /api/v1/workspaces (chỉ trả về các workspace mà công ty người gọi đang tham gia ACTIVE) & PATCH /api/v1/workspaces/{workspaceId} (WORKSPACE:settings.manage; đổi tên ghi WORKSPACE_RENAMED vào outbox_events).
  - POST /api/v1/workspaces/{workspaceId}/join-requests (COMPANY:workspace.join) & GET .../join-requests (WORKSPACE:settings.manage).
  - POST /api/v1/workspaces/{workspaceId}/join-requests/{requestId}/approve|reject (WORKSPACE:settings.manage):      
    - Khi duyệt: nếu (workspace_id, company_id) chưa có thì tạo mới workspace_companies(ACTIVE); nếu từng có trạng thái LEFT thì tái kích hoạt cùng dòng (status = 'ACTIVE', left_at = NULL, joined_at = now()) và ghi audit_logs.
  - GET /api/v1/workspaces/{workspaceId}/companies, PUT /api/v1/workspaces/{workspaceId}/companies/{workspaceCompanyId}/permissions (WORKSPACE:settings.manage):      
    - Cấp/thu hồi Permission Ceiling. Chỉ nhận mã quyền scope = 'WORKSPACE' đang active. Cấm thu hồi WORKSPACE:settings.manage của công ty sở hữu workspace.
  - POST /api/v1/workspaces/{workspaceId}/companies/{workspaceCompanyId}/suspend|remove (WORKSPACE:settings.manage; cấm xóa công ty sở hữu).
  - GET /api/v1/workspaces/{workspaceId}/members, POST /api/v1/workspaces/{workspaceId}/members (COMPANY:workspace.join — cử nhân viên ACTIVE của công ty mình vào workspace), DELETE .../members/{workspaceMembershipId} (chuyển status = 'REVOKED', giữ lịch sử).
- Endpoints quản lý vai trò:      
  - GET/POST /api/v1/companies/{companyId}/roles, PATCH .../roles/{roleId}, PUT .../roles/{roleId}/permissions, PUT /api/v1/companies/{companyId}/members/{membershipId}/roles (COMPANY:role.manage).
  - GET/POST /api/v1/workspaces/{workspaceId}/roles, PATCH .../roles/{roleId}, PUT .../roles/{roleId}/permissions, PUT /api/v1/workspaces/{workspaceId}/members/{workspaceMembershipId}/roles (COMPANY:workspace.join trong đúng workspace_company_id của công ty người gọi).
- Chống leo thang quyền (Bắt buộc):      
  - Company Role: chỉ nhận mã quyền scope = 'COMPANY' thuộc quyền chung hoặc gói công ty đang bật, và người gọi phải đang sở hữu các quyền đó (Company Owner được cấp mọi quyền thuộc quyền chung + gói đang bật của công ty).
  - Workspace Role: chỉ nhận mã quyền scope = 'WORKSPACE' nằm trong Permission Ceiling hiện tại của công ty tại workspace đó.
  - Cấm sửa/xóa vai trò mặc định gây mất quyền cốt lõi của Company Owner.
- Authorization Engine (AuthorizationService bean @authz + AccessQueryRepository):      
  - Dùng 1 câu Native SQL duy nhất cho mỗi phạm vi (không lazy-load JPA, không cache RBAC ở V1 để mọi thu hồi có hiệu lực tức thì):      
    - canSystem(permissionCode): kiểm tra users(ACTIVE) ∩ user_system_roles ∩ system_roles(ACTIVE) ∩ system_role_permissions ∩ permissions(SYSTEM, is_active).
    - canCompany(companyId, permissionCode): kiểm tra users(ACTIVE) ∩ companies(ACTIVE) ∩ company_memberships(ACTIVE, left_at IS NULL) ∩ (quyền chung không thuộc bundle nào HOẶC bundle chứa quyền đó đang bật tại company_bundles với disabled_at IS NULL) ∩ (user là companies.owner_user_id HOẶC có company_roles(ACTIVE) gán quyền đó).
    - canWorkspace(workspaceId, permissionCode): kiểm tra users(ACTIVE) ∩ companies(ACTIVE) ∩ company_memberships(ACTIVE, left_at IS NULL) ∩ workspaces(ACTIVE) ∩ workspace_companies(ACTIVE) ∩ workspace_company_permissions (ceiling) ∩ (bundle chứa quyền đó đang bật ở company_bundles) ∩ workspace_memberships(ACTIVE) ∩ workspace_member_roles ∩ workspace_roles(ACTIVE) ∩ workspace_role_permissions.
  - Áp dụng đồng bộ trên toàn bộ Controller bằng @PreAuthorize("@authz.canCompany(#companyId, '...')") / @PreAuthorize("@authz.canWorkspace(#workspaceId, '...')").
- Khung ABAC TripAccessEvaluator (dựng sẵn cho Sprint 4):      
  - Viết sẵn service kết hợp AuthorizationService (Cổng 1 RBAC) và Native SQL kiểm tra quan hệ trên trips / transport_awards / trip_assignments / trip_stops (Cổng 2 ABAC) với 4 hàm: canManageTrip, canDispatchTrip, canDriveTrip, canViewTripForWorkspace.
1. Không sửa V1, V2, V3 hoặc hạ ddl-auto khỏi validate.
2. Không hardcode JWT secret, mật khẩu admin, hay credential thật trong code/YAML.
3. Không đọc userId/companyId từ header tự khai thay cho JWT.
4. Không đóng băng quyền vào JWT claims — mọi quyết định phân quyền phải kiểm tra live trên PostgreSQL.
5. Không dùng seq_id > last_seen trong OutboxPoller.
6. Không lưu refresh token nguyên văn trong DB hay log ra console/audit.
7. Không thiếu lock FOR UPDATE tại duyệt gia nhập công ty và refresh token rotation.
8. Không để lỗi biên dịch; bảo đảm ứng dụng chạy sạch với ./mvnw.cmd spring-boot:run và hiển thị đầy đủ nhóm API có Bearer Auth trên Swagger UI.
```

</details>
