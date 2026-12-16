# Sprint 5 — Public QR Trace, Cache Invalidation, WebSocket Scoped Topics & Micro-Demo UI

## 1. Tóm tắt và đầu ra

Biến toàn bộ dữ liệu nghiệp vụ và sự kiện bất đồng bộ của Sprint 1–4 thành trải nghiệm trực quan đầu cuối: công bố mã QR truy xuất nguồn gốc công khai theo **strict allowlist** (chỉ Workspace nhận hàng công bố sau khi chốt `goods_receipts` — `6.1A`), cơ chế **Hybrid Snapshot (`6.2`)** kết hợp Redis Cache-Aside và tự xóa cache khi đổi tên/thu hồi chứng nhận, hệ thống hộp thông báo (`notifications`), đẩy realtime qua **Spring WebSocket STOMP với Scoped Topics có kiểm soát RBAC + ABAC**, và bộ **3 trang Micro-Demo UI siêu nhẹ** để trình diễn trực tiếp trên trình duyệt và điện thoại.

Đầu ra chức năng:

- Module `trace`: công bố/làm mới/tạm ngừng `trace_publications` (`6.1A`), sinh `public_token` khó đoán & ảnh QR PNG (ZXing), API công khai `GET /api/v1/public/trace/{token}` (Redis cache TTL 10 phút + fallback DB an toàn + ghép live tên mới nhất của Công ty/Workspace/Sản phẩm theo `6.2`), và `TraceCacheInvalidationConsumer` nghe `domain.events` tự xóa cache.
- Module `realtime`: quản lý `notifications` (REST đọc & đánh dấu đã đọc + REST resync khi reconnect WebSocket), `NotificationConsumer` nghe `domain.events` (dedup `processed_events`), WebSocket STOMP (`/ws`) xác thực JWT + live session lúc `CONNECT`, kiểm tra RBAC/ABAC lúc `SUBSCRIBE` trên Scoped Topics (`/topic/trips/{id}/ops`, `/topic/trips/{id}/workspace/{wsId}`, `/user/queue/notifications`), ngừng bắn GPS cho workspace ngay khi stop hoàn tất, và `RealtimePublisher` interface sẵn sàng mở rộng Redis Pub/Sub đa node.
- Micro-Demo UI (`src/main/resources/static/demo/`): 3 trang HTML/Tailwind/Leaflet thuần nhẹ (`trace.html`, `live-map.html`, `ai-cert.html`) kết nối thẳng REST API & WebSocket của backend.

Giới hạn ngoài phạm vi Sprint 5: chưa triển khai `V4` (`account_tokens`, `ownership_transfer_requests`), bộ API `SYSTEM_ADMIN`, rate limiting phân tán, DLT replay, backup/restore và k6 benchmark (`Sprint 6`).

Nền tảng & ràng buộc cố định: Java 21, Spring Boot 4.0.10, Jackson 3, PostgreSQL + Flyway (`V1`, `V2`, `V3` đã khóa — **cấm sửa migration cũ**), Hibernate `ddl-auto: validate`, Modular Monolith 4 tầng, DTO `record`, Lombok `@RequiredArgsConstructor`, thư viện ZXing (`3.5.4`) đã có sẵn trong `pom.xml`. Không viết test mới; giữ nguyên các test nền đã có.

## 2. Trạng thái và quy ước triển khai

- Trạng thái hiện tại: **Chưa triển khai** (phụ thuộc Sprint 1–4 đã hoàn tất).
- Branch tích hợp sprint: `feat/sprint-5`.
- Quy trình Git tuân thủ mục 3 của [sprint0.md](sprint0.md).
- Quy tắc công khai dữ liệu (Strict Allowlist): **tuyệt đối không** trả giá mua/bán, giá thầu, giá cước vận chuyển, thông tin nhân viên/tài xế, số điện thoại cá nhân, tọa độ GPS chính xác trực tiếp, ảnh POD nội bộ, hoặc bất kỳ điểm giao/lô hàng nào của workspace khác cùng chuyến trong Public QR API.

## 3. Thứ tự task, branch và commit

| Task | Chức năng | Phụ thuộc | Task branch | Commit đề xuất |
|---|---|---|---|---|
| S5-01 | Công bố QR (`trace_publications`, `6.1A`) & Allowlist Snapshot | Sprint 4 | `feat/s5-01-trace-publications` | `feat(trace): publish batch trace snapshots with strict allowlist` |
| S5-02 | Public Trace API, Hybrid Live Names (`6.2`), Redis Cache & QR PNG | S5-01 | `feat/s5-02-public-trace-cache` | `feat(trace): serve cached public trace with live entity names and QR PNG` |
| S5-03 | Kafka Consumer tự xóa Cache khi đổi tên / thu hồi chứng nhận | S5-02 | `feat/s5-03-trace-cache-invalidation` | `feat(trace): invalidate public trace cache on domain updates` |
| S5-04 | Hộp thông báo (`notifications`) & Kafka Notification Consumer | Sprint 4 | `feat/s5-04-notifications` | `feat(realtime): persist deduplicated in-app notifications from domain events` |
| S5-05 | WebSocket STOMP (`/ws`), JWT Auth & ABAC Scoped Topics | S5-04 | `feat/s5-05-websocket-stomp` | `feat(realtime): add authenticated STOMP WebSocket with scoped trip topics` |
| S5-06 | Nối sự kiện Realtime (GPS, Đấu thầu, Giao nhận, AI PDF) & Revocation | S5-05 | `feat/s5-06-realtime-wiring` | `feat(realtime): stream GPS, bidding, receiving and AI updates after commit` |
| S5-07 | Micro-Demo UI (3 trang HTML/Tailwind/Leaflet) | S5-02, S5-06 | `feat/s5-07-micro-demo-ui` | `feat(demo): add QR trace viewer, live GPS map and AI certificate pages` |
| S5-08 | Bàn giao Sprint 5 | S5-01 đến S5-07 | `docs/s5-08-handover` | `docs(sprint5): record trace, WebSocket and demo UI verification` |

## 4. Chi tiết task và tiêu chí nghiệm thu

### S5-01 — Công bố & Quản lý `trace_publications` (`6.1A`)

**Phạm vi file:** `modules/trace/{api,application,domain,infrastructure}/` (`TracePublication*`, `TraceSnapshotBuilder`).

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/batches/{batchId}/trace-publication` (`@authz.canWorkspace(#workspaceId,'WORKSPACE:trace.publish')`, hỗ trợ `Idempotency-Key`): công bố mới hoặc làm mới (`revision_number + 1`) bản công bố QR cho lô.
- `POST /api/v1/workspaces/{workspaceId}/batches/{batchId}/trace-publication/suspend` (`WORKSPACE:trace.publish`): tạm ngừng mã QR (`status = 'SUSPENDED'`).
- `POST /api/v1/workspaces/{workspaceId}/batches/{batchId}/trace-publication/resume` (`WORKSPACE:trace.publish`): mở lại mã QR (`status = 'PUBLISHED'`).

**Công việc:**

- Kiểm tra bắt buộc: `batches` thuộc `workspaceId` và **đã có `goods_receipts`** (đã chốt nhận hàng — `6.1A`).
- Sinh `public_token` bằng `SecureRandom` 24–32 byte mã hóa Base64URL không padding (tuyệt đối không dự đoán từ ID).
- **`TraceSnapshotBuilder` dựng `history_snapshot` (`jsonb`) theo Strict Allowlist:**
  - ID tham chiếu thực thể (để ghép tên mới nhất lúc đọc ở S5-02): `supplierCompanyId`, `carrierCompanyId`, `distributorCompanyId`, `workspaceId`, `supplierProductId`, `workspaceProductId`.
  - Thông tin sản phẩm snapshot lúc phát hành (`specification`, `unitCode`, `unitName`).
  - Chu kỳ sản xuất (`name`, `productionType`, `startedOn`, `endedOn`) và danh sách **chỉ các `production_journal_revisions` có `is_published = true`** (tên loại hoạt động, `occurredAt`, `data` đã lọc).
  - Danh sách chứng nhận từ `batch_certificates`: tên chứng nhận, số chứng nhận, tổ chức cấp, phạm vi, `validFrom`, `validUntil`, trạng thái thu hồi tại thời điểm công bố (chứng nhận hết hạn về sau **không bị xóa khỏi lịch sử**).
  - **Mốc vận chuyển cắt đúng phạm vi lô:** chỉ lấy các `trip_events` (`DEPARTED`, `PROVINCE_ENTERED`, `STOP_ARRIVED`) có **`occurred_at BETWEEN trip_batches.loaded_at AND goods_receipts.received_at`** (chỉ lưu `areaNameSnapshot`, `eventType`, `occurredAt` — không lưu tọa độ GPS chính xác và tuyệt đối không lấy các tỉnh sau điểm giao của lô này!).
  - Thông tin nhận hàng công khai: `receivedAt`, `receivedQuantity`, `unitCode` (không lưu `receivedBy`, không lưu ảnh POD nội bộ).
- Ghi `audit_logs` + `outbox_events(topic="domain.events", eventType="TRACE_PUBLICATION_CHANGED")`.

**Tiêu chí nghiệm thu:**

- Không công bố được lô chưa chốt `goods_receipts` (`422`); payload `history_snapshot` không chứa giá, nhân viên, POD hay điểm giao của siêu thị khác.

**Commit gợi ý:** `feat(trace): publish batch trace snapshots with strict allowlist`

---

### S5-02 — Public Trace API (`6.2`), Redis Cache-Aside & Sinh QR PNG (ZXing)

**Phạm vi file:** `modules/trace/{api,application,infrastructure}/` (`PublicTraceController`, `PublicTraceReadService`, `QrCodeService`), `config/SecurityConfiguration.java`, `application.yaml`, `.env.example`.

**Endpoints & Quyền:**

- `GET /api/v1/public/trace/{token}` (`permitAll()`): trả JSON truy xuất nguồn gốc công khai; nếu `status = 'SUSPENDED'` hoặc không tồn tại trả `404` (không phân biệt để tránh dò token).
- `GET /api/v1/public/trace/{token}/qr` (`permitAll()`, trả `image/png`): sinh ảnh QR PNG kích thước 360x360 bằng ZXing trỏ tới `${APP_PUBLIC_TRACE_BASE_URL}{token}`.

**Công việc:**

- Mở `permitAll()` trong `SecurityConfiguration` chỉ cho `GET /api/v1/public/trace/**` và `GET /demo/**`.
- **Hybrid Read & Redis Cache-Aside (`6.2`):**
  1. Đọc khóa Redis `trace:public:{token}` (TTL `10 phút`). Nếu hit → trả ngay.
  2. Nếu miss (hoặc Redis lỗi → **fallback an toàn** có giới hạn xuống DB, không làm sập endpoint):
     - Đọc `trace_publications` (`status = 'PUBLISHED'`) kèm 1 câu SQL nhẹ lấy **tên mới nhất hiện tại** của `companies.name` (Supplier, Carrier, Distributor), `workspaces.name`, `workspace_products.name`, `supplier_products.name`, cùng trạng thái thu hồi hiện tại của các chứng nhận liên kết.
     - Ghép `history_snapshot` (bất biến) + tên hiển thị hiện tại (`6.2`) thành DTO công khai.
     - Ghi lại vào Redis (TTL `10 phút` + jitter nhẹ `0–60s` chống cache stampede).

**Tiêu chí nghiệm thu:**

- Quét/gọi `/api/v1/public/trace/{token}` trả đúng dữ liệu công khai; lần 2 hit Redis; tắt Redis vẫn trả `200` qua fallback DB; `/qr` trả ảnh PNG quét được trên điện thoại.

**Commit gợi ý:** `feat(trace): serve cached public trace with live entity names and QR PNG`

---

### S5-03 — Kafka Consumer tự xóa Cache khi đổi tên hoặc thu hồi (`6.2`)

**Phạm vi file:** `modules/trace/infrastructure/TraceCacheInvalidationConsumer.java`.

**Công việc:**

- Lắng nghe `domain.events` (consumer group `trace-cache-invalidator`, dedup qua `processed_events`):
  - `TRACE_PUBLICATION_CHANGED` → xóa ngay khóa `trace:public:{token}` tương ứng.
  - `COMPANY_RENAMED`, `WORKSPACE_RENAMED`, `SUPPLIER_PRODUCT_RENAMED`, `WORKSPACE_PRODUCT_RENAMED`, `CERTIFICATE_REVOKED` → truy vấn danh sách `public_token` của các `trace_publications` bị ảnh hưởng và xóa toàn bộ khóa Redis tương ứng.
- Nếu sự kiện là `CERTIFICATE_REVOKED`: đánh dấu cờ thu hồi cho chứng nhận đó khi làm mới snapshot/đọc live để người tiêu dùng thấy rõ trạng thái thu hồi mới nhất.

**Tiêu chí nghiệm thu:**

- Đổi tên công ty hoặc sản phẩm → trong vòng vài giây `OutboxPoller` → Kafka → `TraceCacheInvalidationConsumer` xóa cache → gọi lại Public QR API thấy ngay tên mới (`6.2`).

**Commit gợi ý:** `feat(trace): invalidate public trace cache on domain updates`

---

### S5-04 — Hộp thông báo (`notifications`) & Kafka Notification Consumer

**Phạm vi file:** `modules/realtime/{api,application,domain,infrastructure}/` (`Notification*`, `NotificationConsumer`).

**Endpoints & Quyền:**

- `GET /api/v1/notifications` (`isAuthenticated()`, phân trang, lọc `unreadOnly=true|false`): đọc danh sách thông báo của chính user hiện tại (dùng để **REST resync** khi WebSocket reconnect).
- `POST /api/v1/notifications/{notificationId}/read` & `POST /api/v1/notifications/read-all` (`isAuthenticated()`).

**Công việc:**

- `NotificationConsumer` lắng nghe `domain.events` (consumer group `notification-worker`, dedup qua `processed_events` và `UQ (user_id, source_event_id, type)`):
  - Xác định đúng danh sách `user_id` được phép nhận cho từng loại sự kiện (`COMPANY_MEMBER_JOINED`, `SUPPLY_BID_SUBMITTED` → chỉ người có `WORKSPACE:order.manage` của bên mua, `SUPPLY_ORDER_AWARDED`, `SUPPLY_AWARD_REVOKED`, `TRANSPORT_AWARDED`, `TRIP_STARTED`, `TRIP_STOP_ARRIVED`, `GOODS_RECEIVED`, `AI_EXTRACTION_COMPLETED`, `AI_EXTRACTION_FAILED`).
  - Lọc nội dung an toàn (`title`, `body`, `targetType`, `targetId`) — tuyệt đối không đưa giá thầu đối thủ hay dữ liệu bí mật vào `body`.
  - Lưu vào `notifications` và gọi `RealtimePublisher.sendToUser(...)` (khi có kết nối ở S5-05).

**Tiêu chí nghiệm thu:**

- Replay sự kiện Kafka không tạo thông báo trùng; user A không đọc hoặc đánh dấu đã đọc thông báo của user B (`404`).

**Commit gợi ý:** `feat(realtime): persist deduplicated in-app notifications from domain events`

---

### S5-05 — WebSocket STOMP (`/ws`), Xác thực JWT & ABAC Scoped Topics

**Phạm vi file:** `config/WebSocketConfiguration.java`, `modules/realtime/infrastructure/` (`StompAuthChannelInterceptor`, `WebSocketSessionRegistry`, `StompRealtimePublisher`), `modules/realtime/application/RealtimePublisher.java`.

**Công việc:**

- Cấu hình STOMP endpoint `/ws` (hỗ trợ native WebSocket + SockJS fallback; allowed origins lấy từ biến cấu hình `APP_WS_ALLOWED_ORIGINS`, mặc định loopback).
- **`StompAuthChannelInterceptor` (`ChannelInterceptor`):**
  - Tại frame **`CONNECT`**: đọc header `Authorization: Bearer <JWT>` → xác minh bằng `JwtDecoder` **và** kiểm tra live session `AuthSessionRepository.valid(userId, sessionId)` (tương đương `SessionValidationFilter`) → gắn `ActorPrincipal` vào session và đăng ký vào `WebSocketSessionRegistry`. Token sai hoặc session đã thu hồi → từ chối kết nối.
  - Tại frame **`SUBSCRIBE`**: kiểm tra quyền chặt chẽ theo từng pattern destination:
    - `/user/queue/notifications` → cho phép user đã xác thực.
    - `/topic/trips/{tripId}/ops` → kiểm tra `@tripAccess.canViewTripAsParticipant(tripId)` (Organizer / Awarded Carrier / Assigned Driver).
    - `/topic/trips/{tripId}/workspace/{workspaceId}` → kiểm tra `@tripAccess.canViewTripForWorkspace(tripId, workspaceId)` **và** stop của `workspaceId` trên chuyến **chưa `COMPLETED`**.
    - Mọi destination khác → từ chối (`AccessDeniedException`).
- Thiết kế interface `RealtimePublisher` (`publishToTopic`, `sendToUser`, `disconnectUserSessions`) để V1 chạy single-node gọn nhẹ và sẵn sàng mở rộng Redis Pub/Sub nếu scale đa node.

**Tiêu chí nghiệm thu:**

- Kết nối WebSocket không có JWT hợp lệ bị từ chối; Workspace B subscribe kênh `/ops` hoặc kênh `/workspace/{wsC}` bị chặn ngay; Workspace B không nhận được GPS của chuyến sau khi stop của B đã `COMPLETED`.

**Commit gợi ý:** `feat(realtime): add authenticated STOMP WebSocket with scoped trip topics`

---

### S5-06 — Nối luồng đẩy Realtime sau Commit & Ngắt kết nối khi Thu hồi quyền

**Phạm vi file:** `modules/realtime/infrastructure/RealtimeEventBridge.java`, cập nhật hooks nhỏ trong `GpsProcessingService`, `AuthService`, `CompanyService`, `WorkspaceService`.

**Công việc:**

- **Chỉ phát sau khi DB đã commit** (qua Kafka consumer hoặc `@TransactionalEventListener(phase = AFTER_COMMIT)`):
  - Từ `GpsProcessingService`: đẩy tọa độ live & mốc `PROVINCE_ENTERED` tới `/topic/trips/{id}/ops` và **chỉ tới** các `/topic/trips/{id}/workspace/{wsId}` có stop đang `PENDING | ARRIVED`.
  - Khi `TRIP_STOP_COMPLETED`: đẩy event `STOP_TRACKING_ENDED` vào `/topic/trips/{id}/workspace/{wsId}` để client ngừng theo dõi xe.
  - Từ `NotificationConsumer`: đẩy thông báo mới (báo giá, trúng thầu, giao nhận, kết quả AI) tới `/user/queue/notifications`.
- **Thu hồi kết nối đang mở:** Khi `logout`, `refresh reuse detected`, `suspend member/company`, hoặc `remove workspace partner` → gọi `RealtimePublisher.disconnectUserSessions(userId)` để ngắt phiên STOMP đang mở của user bị ảnh hưởng.

**Tiêu chí nghiệm thu:**

- Không bao giờ đẩy WebSocket cho transaction bị rollback; chạy `gps-simulator.ps1` thấy client nối `/ops` và `/workspace/{wsId}` nhận tọa độ realtime, và kênh của workspace ngừng nhận ngay sau khi chốt `goods_receipts`.

**Commit gợi ý:** `feat(realtime): stream GPS, bidding, receiving and AI updates after commit`

---

### S5-07 — Micro-Demo UI (3 trang HTML/Tailwind/Leaflet siêu nhẹ)

**Phạm vi file:** `src/main/resources/static/demo/` (`index.html`, `trace.html`, `live-map.html`, `ai-cert.html`, `common.js`).

**Công việc:**

- Không cần build tool Node/React phức tạp — viết thuần HTML5 + Tailwind CDN + Leaflet CDN + STOMPjs CDN, phục vụ trực tiếp tại `http://localhost:8080/demo/`:
  1. **`trace.html?token=...` (Public QR Trace Viewer):** Gọi `GET /api/v1/public/trace/{token}`, hiển thị đẹp mắt trên cả điện thoại & desktop: tên sản phẩm, công ty sản xuất/vận chuyển/phân phối, danh sách chứng nhận (badge còn hạn / lịch sử / đã thu hồi), timeline nhật ký sản xuất đã duyệt, hành trình tỉnh/thành đã đi qua, và nút tải ảnh QR PNG.
  2. **`live-map.html` (Live GPS Tracking Map):** Nhập JWT + `tripId` + chọn kênh (`ops` hoặc `workspace/{wsId}`), tải vị trí ban đầu qua REST resync (`latest-position` + `trip_events`), nối STOMP WebSocket `/ws`, vẽ tuyến đường + marker xe tải di chuyển mượt trên bản đồ Leaflet và log mốc tỉnh/thành tự nhảy khi chạy `scripts/gps-simulator.ps1`.
  3. **`ai-cert.html` (AI Certificate Inspector):** Nhập JWT + `companyId`, chọn file PDF chứng nhận → tự chạy luồng 3 bước: `presign-upload` → `PUT` thẳng lên MinIO → `verify` → gọi `extract-jobs` → lắng nghe WebSocket `/user/queue/notifications` (kèm fallback poll) tự điền kết quả trích xuất của Anthropic vào form → bấm nút nộp & duyệt chứng nhận ngay trên trang.
- Ghi chú vận hành LAN demo trong doc: khi muốn lấy điện thoại quét QR qua Wi-Fi LAN, đặt `SERVER_ADDRESS=0.0.0.0` và `APP_PUBLIC_TRACE_BASE_URL=http://<LAN_IP>:8080/demo/trace.html?token=` trong `.env` (vẫn giữ PG/Redis/Kafka/MinIO ở `127.0.0.1`).

**Tiêu chí nghiệm thu:**

- Mở 3 trang tại `http://localhost:8080/demo/` chạy mượt không lỗi CORS/console; quét QR trên điện thoại ra đúng trang `trace.html`; chạy `gps-simulator.ps1` thấy xe chạy trực quan trên bản đồ.

**Commit gợi ý:** `feat(demo): add QR trace viewer, live GPS map and AI certificate pages`

---

### S5-08 — Bàn giao Sprint 5

**Phạm vi file:** `docs/sprint5.md`.

**Công việc:**

- Build sạch với `-Dmaven.test.skip=true`, chạy backend kiểm chứng luồng Public QR, Cache invalidation, WebSocket Scoped Topics và cả 3 trang Micro-Demo UI, ghi bằng chứng theo ngày vào `docs/sprint5.md`.

**Commit gợi ý:** `docs(sprint5): record trace, WebSocket and demo UI verification`

---

## 5. Checkpoint và Gate tích hợp

### Checkpoint A — Sau S5-03
- Public QR API trả đúng allowlist không lộ dữ liệu nhạy cảm; Redis cache-aside hoạt động và tự xóa cache khi đổi tên công ty/sản phẩm hoặc thu hồi chứng nhận.

### Checkpoint B — Sau S5-06
- Notifications dedup sạch; WebSocket STOMP xác thực JWT/live session, chặn subscribe trái phép, đẩy GPS/AI/bidding sau commit và ngắt kết nối khi thu hồi quyền.

### Checkpoint C — Trước tích hợp `main` (Sau S5-08)
- 3 trang Micro-Demo UI hoạt động trọn vẹn với dữ liệu thật; không rò rỉ secret trong HTML/JS; `V1`/`V2`/`V3` nguyên vẹn.

## 6. Theo dõi branch/commit thực tế

| Task | Branch thực tế | Base SHA | Commit SHA | Kiểm chứng thực tế | PR / Review / Trạng thái |
|---|---|---|---|---|---|
| S5-01 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S5-02 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S5-03 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S5-04 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S5-05 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S5-06 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S5-07 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S5-08 | Chưa ghi nhận | — | — | — | Chưa thực hiện |

## 7. Ranh giới với Sprint 6

Sprint 5 hoàn tất toàn bộ tính năng nghiệp vụ cốt lõi và giao diện demo trực quan. Sprint 6 trong [sprint6.md](sprint6.md) tập trung hoàn thiện 2 bảng Hardening (`V4`: `account_tokens`, `ownership_transfer_requests`), bộ API `SYSTEM_ADMIN`, rate limiting phân tán, DLT replay, script seed Golden Path, backup/restore PostgreSQL và đo tải thực tế k6.
