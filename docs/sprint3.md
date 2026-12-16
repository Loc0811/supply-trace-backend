# Sprint 3 — Đơn cung cấp, Đấu thầu kín, Thu hồi/Chọn lại (4B) & Lô thực hiện

## 1. Tóm tắt và đầu ra

Triển khai toàn bộ lõi thương mại kết nối giữa Workspace (bên mua) và Supplier (bên cung cấp): khởi tạo và phát hành đơn cung cấp có snapshot quy cách sản phẩm, chỉ định trực tiếp (hỗ trợ tự cung cấp nội bộ `1A`), đấu thầu kín có lịch sử sửa giá append-only, đóng thầu khi hết hạn hoặc đóng sớm (`3A`), chốt đối tác thắng và tạo lô hàng nguyên tử trong 1 transaction, thu hồi đối tác sau award để chọn lại (`4B`), và hoàn thiện lô gắn chu kỳ sản xuất + chứng nhận theo đúng số lượng đặt (`5.1`).

Đầu ra chức năng:

- Module `procurement`: vòng đời `supply_orders` (`DRAFT` → `OPEN_DIRECT` / `OPEN_FOR_BIDDING` → `BIDDING_CLOSED` → `AWARDED` → `COMPLETED` / `CANCELLED`), chỉ định trực tiếp `supply_invitations`, đấu thầu kín `supply_bids` + `supply_bid_revisions`, chốt & thu hồi `supply_awards` (`4B`).
- Module `batch`: sinh `batches` 1–1 nguyên tử theo `supply_awards`, gắn `production_cycle_id`, gắn chứng nhận `batch_certificates` (kiểm chủ thể + đã duyệt + hiệu lực), xác nhận `prepared_quantity == requested_quantity` (`5.1`) để đưa lô sang `READY`.
- Đồng bộ lại guard tắt gói `SUPPLY` trong `CompanyOperationsRepository` để kiểm tra thêm các lời mời `PENDING` / hồ sơ thầu đang mở.

Giới hạn ngoài phạm vi Sprint 3: chưa triển khai gom lô lên chuyến xe, đấu thầu vận chuyển, GPS, nhận hàng/nhập kho (`Sprint 4`), công bố QR Public Trace & đẩy WebSocket báo giá/trúng thầu (`Sprint 5` — ở Sprint 3 các sự kiện `SUPPLY_BID_SUBMITTED`, `SUPPLY_ORDER_AWARDED`, `SUPPLY_AWARD_REVOKED`, `BATCH_READY` được ghi sẵn vào `outbox_events`).

Nền tảng & ràng buộc cố định: Java 21, Spring Boot 4.0.10, Jackson 3, PostgreSQL + Flyway (`V1`, `V2`, `V3` đã khóa — **cấm sửa migration cũ**), Hibernate `ddl-auto: validate`, Modular Monolith 4 tầng, DTO `record`, Lombok `@RequiredArgsConstructor`, dùng `IdempotencyService` cho các thao tác tạo đơn/award/thu hồi, `AuditLogService` & `OutboxService` (`Propagation.MANDATORY`). Không viết test mới; giữ nguyên các test nền đã có.

## 2. Trạng thái và quy ước triển khai

- Trạng thái hiện tại: **Chưa triển khai** (phụ thuộc Sprint 1 & Sprint 2 đã hoàn tất).
- Branch tích hợp sprint: `feat/sprint-3`.
- Quy trình Git tuân thủ mục 3 của [sprint0.md](sprint0.md).
- Thứ tự khóa chuẩn chống deadlock cho Sprint 3: luôn khóa **`supply_orders` (`FOR UPDATE`)** trước khi khóa/ghi `supply_invitations`, `supply_bids`, `supply_awards`, `batches`.

## 3. Thứ tự task, branch và commit

| Task | Chức năng | Phụ thuộc | Task branch | Commit đề xuất |
|---|---|---|---|---|
| S3-01 | Đơn cung cấp (`supply_orders`) & Snapshot | Sprint 2 | `feat/s3-01-supply-orders` | `feat(procurement): manage supply orders with product snapshots` |
| S3-02 | Chỉ định trực tiếp (`supply_invitations`, `1A`) | S3-01 | `feat/s3-02-supply-invitations` | `feat(procurement): add direct supply invitations with internal supply` |
| S3-03 | Đấu thầu kín (`supply_bids` + revisions, `3A`) | S3-01 | `feat/s3-03-supply-bidding` | `feat(procurement): implement sealed supply bidding and revisions` |
| S3-04 | Chọn thắng nguyên tử (`supply_awards` + `batches`) | S3-02, S3-03 | `feat/s3-04-atomic-award-batch` | `feat(procurement): atomically award supply orders and create batches` |
| S3-05 | Thu hồi đối tác & Chọn lại (`4B`) | S3-04 | `feat/s3-05-award-revocation` | `feat(procurement): revoke supply awards and reopen order selection` |
| S3-06 | Chuẩn bị lô, Chứng nhận lô & `READY` (`5.1`) | S3-04 | `feat/s3-06-batch-preparation` | `feat(batch): link cycles, certificates and ready validation for batches` |
| S3-07 | Cập nhật guard tắt gói `SUPPLY` & Bàn giao | S3-05, S3-06 | `docs/s3-07-handover` | `docs(sprint3): update supply bundle guard and handover record` |

## 4. Chi tiết task và tiêu chí nghiệm thu

### S3-01 — Khởi tạo, phát hành & hủy `supply_orders`

**Phạm vi file:** `modules/procurement/{api,application,domain,infrastructure}/` (`SupplyOrder*`).

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/supply-orders` (`@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')`, hỗ trợ `Idempotency-Key`): tạo đơn ở trạng thái `DRAFT`.
- `PATCH /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}` (`WORKSPACE:order.manage`): chỉ cho sửa khi đang `DRAFT`.
- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/publish` (`WORKSPACE:order.manage`): chụp `product_snapshot` (mã, tên, quy cách `specification`, mã đơn vị tại thời điểm phát hành), validate `requested_quantity` khớp `units.allows_fraction`, chuyển `DRAFT -> OPEN_DIRECT` hoặc `OPEN_FOR_BIDDING`.
- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/cancel` (`WORKSPACE:order.manage`): hủy đơn (khi chưa `COMPLETED` và nếu đang `AWARDED` thì lô chưa lên xe).
- `GET /api/v1/workspaces/{workspaceId}/supply-orders` & `GET .../{orderId}`:
  - Bên mua (`WORKSPACE:order.manage`): xem toàn bộ đơn của workspace.
  - Supplier (`WORKSPACE:order.respond`): chỉ xem các đơn đã phát hành mà mình đủ điều kiện thấy (đơn `OPEN_FOR_BIDDING`/`BIDDING_CLOSED` có sản phẩm mình đã mapping `APPROVED`, hoặc đơn mời trực tiếp mình, hoặc đơn mình đã trúng).

**Công việc:**

- Bắt buộc khai báo `selection_method` (`DIRECT | BIDDING`) và `shipping_responsibility` (`SUPPLIER_ARRANGED | BUYER_PICKUP`).
- Khi `selection_method = 'BIDDING'`, bắt buộc `bid_deadline` nằm trong tương lai (so với `CURRENT_TIMESTAMP` của DB).
- Cho phép chuyển đổi `OPEN_DIRECT -> OPEN_FOR_BIDDING` khi không còn lời mời `PENDING` (cập nhật `selection_method` và `bid_deadline`).

**Tiêu chí nghiệm thu:**

- Đơn đã phát hành không sửa được `product_snapshot`, `requested_quantity`, `unit_id`; đơn vị không cho số lẻ (`BOX`, `PIECE`) từ chối `10.5` bằng `422`.

**Commit gợi ý:** `feat(procurement): manage supply orders with product snapshots`

---

### S3-02 — Chỉ định trực tiếp (`supply_invitations` & hỗ trợ `1A`)

**Phạm vi file:** `modules/procurement/{api,application,domain,infrastructure}/` (`SupplyInvitation*`).

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/invitations` (`WORKSPACE:order.manage`, hỗ trợ `Idempotency-Key`): gửi lời mời kèm `supplierCompanyId`, `supplierProductId`, `offeredUnitPrice > 0`, `expiresAt`.
- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/invitations/{invitationId}/cancel` (`WORKSPACE:order.manage`): hủy lời mời đang `PENDING`.
- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/invitations/{invitationId}/accept|reject` (`WORKSPACE:order.respond` — kiểm tra `actor.companyId == invitation.supplierCompanyId`).

**Công việc:**

- Kiểm tra khi mời và kiểm tra lại lúc `accept`: công ty Supplier đang `ACTIVE` trong workspace, bật gói `SUPPLY`, có `product_mappings(APPROVED)` khớp `(supplierProductId, order.workspaceProductId)`, và chưa quá `expires_at` (theo giờ DB).
- **Hỗ trợ `1A`:** `supplierCompanyId` được phép trùng `workspace.owner_company_id` nếu công ty sở hữu bật cả `DISTRIBUTION` + `SUPPLY` và có mapping `APPROVED`.
- Bảo vệ tối đa 1 lời mời `PENDING` trên mỗi đơn (khóa `supply_orders` + `PUQ (order_id) WHERE status = 'PENDING'`).
- Khi `accept`: gọi thẳng luồng chốt nguyên tử của S3-04 để tạo `supply_awards(ACTIVE)` + `batches(PREPARING)` trong cùng 1 transaction.

**Tiêu chí nghiệm thu:**

- Không gửi được 2 lời mời `PENDING` đồng thời cho cùng 1 đơn (`409`); lời mời quá hạn không chấp nhận được (`422`); chủ workspace tự cung cấp `1A` hoạt động trơn tru.

**Commit gợi ý:** `feat(procurement): add direct supply invitations with internal supply`

---

### S3-03 — Đấu thầu kín (`supply_bids` + `supply_bid_revisions`, đóng thầu `3A`)

**Phạm vi file:** `modules/procurement/{api,application,domain,infrastructure}/` (`SupplyBid*`).

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/bids` (`WORKSPACE:order.respond`): nộp giá mới, sửa giá (tạo `revision_number + 1`, đổi `is_current = true`), hoặc nộp lại sau khi rút (trước hạn).
- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/bids/withdraw` (`WORKSPACE:order.respond`): rút hồ sơ dự thầu của công ty mình trước hạn.
- `GET /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/bids`:
  - **Đấu thầu kín tuyệt đối:** Supplier chỉ thấy duy nhất hồ sơ & lịch sử revision của **chính công ty mình**; Bên mua (`WORKSPACE:order.manage`) thấy toàn bộ danh sách hồ sơ dự thầu của đơn.
- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/close-bidding` (`WORKSPACE:order.manage`): **đóng nhận giá sớm (`3A`)**, đặt `status = 'BIDDING_CLOSED'`, `bidding_closed_at = CURRENT_TIMESTAMP`.
- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/reopen-bidding` (`WORKSPACE:order.manage`): gia hạn `bid_deadline` mới nếu đang `BIDDING_CLOSED` và chưa chọn ai.

**Công việc:**

- **Cấm đấu thầu ảo (`1A`):** Chặn `actor.companyId == workspace.owner_company_id` nộp `supply_bids` (`403/422`).
- Khóa `supply_orders` và so sánh **`CURRENT_TIMESTAMP < bid_deadline` ngay bằng giờ PostgreSQL** (không tin đồng hồ máy client) + `status == 'OPEN_FOR_BIDDING'`.
- Mỗi lần sửa giá: tắt `is_current = false` trên revision cũ, chèn revision mới `is_current = true` trong cùng transaction (khớp `PUQ (bid_id) WHERE is_current = true` — không Circular FK).
- Ghi `outbox_events(topic="domain.events", eventType="SUPPLY_BID_SUBMITTED")` (không nhét giá đối thủ vào payload thông báo broadcast!).

**Tiêu chí nghiệm thu:**

- Sửa/rút giá sau `bid_deadline` hoặc sau khi đóng sớm bị chặn `422`; đối thủ không đọc được giá của nhau; lịch sử revision cũ còn nguyên.

**Commit gợi ý:** `feat(procurement): implement sealed supply bidding and revisions`

---

### S3-04 — Chọn người thắng nguyên tử (`supply_awards` + `batches`)

**Phạm vi file:** `modules/procurement/{api,application,domain,infrastructure}/` (`SupplyAward*`), `modules/batch/application/BatchCreationService.java`.

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/award` (`WORKSPACE:order.manage`, hỗ trợ `Idempotency-Key`): nhận `bidId` (chọn revision đang `is_current = true` tại thời điểm chọn — không bắt buộc chọn giá thấp nhất, không bắt buộc ghi lý do).

**Công việc:**

- **Điều kiện chọn (`3A`):** Đơn đang ở `BIDDING_CLOSED` **hoặc** đang ở `OPEN_FOR_BIDDING` nhưng `CURRENT_TIMESTAMP >= bid_deadline` (lúc đó tự ghi nhận `bidding_closed_at = bid_deadline`).
- **Transaction nguyên tử với `SELECT ... FOR UPDATE` trên `supply_orders`:**
  1. Kiểm tra chưa có `supply_awards` nào `status = 'ACTIVE'`.
  2. Kiểm tra `supply_bids` ở trạng thái `SUBMITTED`, lấy revision `is_current = true` (snapshot `unit_price`).
  3. Kiểm tra lại công ty thắng vẫn `ACTIVE` trong workspace, còn gói `SUPPLY` và mapping còn `APPROVED`.
  4. Chèn `supply_awards(status='ACTIVE')`.
  5. Cập nhật bid thắng thành `SELECTED`, các bid `SUBMITTED` còn lại thành `NOT_SELECTED`, đơn thành `AWARDED`.
  6. Gọi `BatchCreationService.createForAward(...)` tạo `batches(status='PREPARING', unit_id=order.unit_id, code=...)` gắn 1–1 với `award_id`.
  7. Ghi `audit_logs` (`selected_by`, `selected_at`, `unit_price`) + `outbox_events(topic="domain.events", eventType="SUPPLY_ORDER_AWARDED")`.

**Tiêu chí nghiệm thu:**

- Hai request chọn 2 supplier khác nhau gửi song song chỉ cho phép đúng 1 `supply_awards(ACTIVE)` và 1 `batches` được tạo; retry cùng `Idempotency-Key` không tạo thêm bản ghi.

**Commit gợi ý:** `feat(procurement): atomically award supply orders and create batches`

---

### S3-05 — Thu hồi đối tác sau Award & Chọn lại (`4B`)

**Phạm vi file:** `modules/procurement/application/`, `modules/batch/application/`.

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/supply-orders/{orderId}/awards/{awardId}/revoke` (`WORKSPACE:order.manage`, hỗ trợ `Idempotency-Key`): nhận `reason` (bắt buộc không rỗng) và `reopenMode` (`OPEN_DIRECT` | `OPEN_FOR_BIDDING` kèm `newBidDeadline` | `BIDDING_CLOSED` để chọn bid khác còn lại).

**Công việc:**

- Lock `supply_orders` (`FOR UPDATE`) → lock `batches` đang hiệu lực của đơn:
  1. Kiểm tra `batches.status IN ('PREPARING', 'READY')` và **không tồn tại `trip_batches` với `released_at IS NULL`** (nếu lô đã xếp chuyến/đang vận chuyển → chặn `422`).
  2. Cập nhật `batches`: `status = 'CANCELLED', cancelled_at = now()` (giải phóng `PUQ (order_id) WHERE status <> 'CANCELLED'`).
  3. Cập nhật `supply_awards`: `status = 'REVOKED', revoked_by = actor, revoked_at = now(), revocation_reason = reason` (giải phóng `PUQ (order_id) WHERE status = 'ACTIVE'`).
  4. Cập nhật `supply_orders.status` theo `reopenMode` (nếu quay về `BIDDING_CLOSED` thì giữ nguyên bid thắng cũ là `WITHDRAWN`/`NOT_SELECTED` hoặc đánh dấu không chọn lại tùy chính sách, các bid `NOT_SELECTED` hợp lệ khác chuyển về `SUBMITTED` để chọn lại).
  5. Ghi `audit_logs` + `outbox_events(topic="domain.events", eventType="SUPPLY_AWARD_REVOKED")`.

**Tiêu chí nghiệm thu:**

- Giữ nguyên lịch sử `supply_awards(REVOKED)` và `batches(CANCELLED)`; chọn đối tác mới trên đúng đơn cũ tạo được `supply_awards(ACTIVE)` và `batches` mới mà không đụng constraint.

**Commit gợi ý:** `feat(procurement): revoke supply awards and reopen order selection`

---

### S3-06 — Module `batch`: Chuẩn bị lô, Chứng nhận lô & Đưa lên `READY` (`5.1`)

**Phạm vi file:** `modules/batch/{api,application,domain,infrastructure}/` (`Batch*`, `BatchCertificate*`).

**Endpoints & Quyền:**

- `GET /api/v1/companies/{companyId}/batches` & `GET .../batches/{batchId}` (member công ty Supplier; thêm endpoint `GET /api/v1/workspaces/{workspaceId}/batches` cho bên mua xem lô thuộc workspace mình).
- `PATCH /api/v1/companies/{companyId}/batches/{batchId}/preparation` (`@authz.canCompany(#companyId,'COMPANY:batch.manage')`): gắn `productionCycleId` và cập nhật `preparedQuantity` khi lô đang `PREPARING`.
- `PUT /api/v1/companies/{companyId}/batches/{batchId}/certificates` (`COMPANY:batch.manage`): gắn/gỡ danh sách `certificateRevisionId` vào `batch_certificates` khi lô đang `PREPARING` hoặc `READY`.
- `POST /api/v1/companies/{companyId}/batches/{batchId}/ready` (`COMPANY:batch.manage`): chuyển `PREPARING -> READY`, ghi `ready_at = now()`.

**Công việc:**

- Khi gắn `productionCycleId`: xác nhận chu kỳ thuộc đúng `(companyId, batch.supplierProductId)` và không ở trạng thái `CANCELLED` (khớp Composite FK `MATCH SIMPLE`).
- Khi gắn `batch_certificates`: kiểm tra từng `certificate_revision_id` thỏa đủ:
  1. `is_published = true` và `review_status = 'APPROVED'`.
  2. `certificates.status = 'ACTIVE'` và thuộc công ty Supplier (`company_id == companyId`).
  3. Còn hiệu lực tại thời điểm gắn (`valid_from <= CURRENT_DATE` và `valid_until IS NULL OR valid_until >= CURRENT_DATE`).
- **Quy tắc `5.1` khi bấm `READY`:** Bắt buộc đã có `production_cycle_id` và **`prepared_quantity.compareTo(order.requestedQuantity) == 0`** (PostgreSQL trigger `batch_ready_guard` từ Sprint 0 cũng sẽ chặn kép nếu sai lệch!).
- Ghi `audit_logs` + `outbox_events(topic="domain.events", eventType="BATCH_READY")`.

**Tiêu chí nghiệm thu:**

- Lô thiếu chu kỳ sản xuất hoặc `prepared_quantity != requested_quantity` không lên `READY` được (`422`); chứng nhận chưa duyệt hoặc hết hạn hoặc của công ty khác bị chặn.

**Commit gợi ý:** `feat(batch): link cycles, certificates and ready validation for batches`

---

### S3-07 — Cập nhật guard tắt gói `SUPPLY` & Bàn giao Sprint 3

**Phạm vi file:** `modules/company/infrastructure/CompanyOperationsRepository.java`, `docs/sprint3.md`.

**Công việc:**

- Bổ sung vào `hasOpenWork(company, "SUPPLY")` kiểm tra thêm `supply_invitations(status='PENDING')` và `supply_bids(status='SUBMITTED')` trên đơn chưa đóng/hủy để không tắt gói `SUPPLY` giữa chừng khi đang dự thầu.
- Build sạch với `-Dmaven.test.skip=true`, chạy backend kiểm tra Swagger UI nhóm `Procurement` & `Batches`, ghi bằng chứng thực tế vào `docs/sprint3.md`.

**Commit gợi ý:** `docs(sprint3): update supply bundle guard and handover record`

---

## 5. Checkpoint và Gate tích hợp

### Checkpoint A — Sau S3-03
- Tạo đơn, phát hành `DIRECT`/`BIDDING`, tự cung cấp `1A`, nộp/sửa/rút giá kín và đóng thầu sớm `3A` hoạt động chuẩn; đấu thầu kín không lộ giá giữa các đối thủ.

### Checkpoint B — Sau S3-06
- Award tạo lô 1–1 nguyên tử; thu hồi `4B` giữ lịch sử và chọn lại được đối tác mới; gắn chu kỳ + chứng nhận và ép đúng `prepared_quantity == requested_quantity` (`5.1`).

### Checkpoint C — Trước tích hợp `main`
- Không có deadlock giữa `supply_orders` và `batches`; mọi lệnh ghi trọng yếu có `Idempotency-Key`, `AuditLog` và `OutboxEvent`; `V1`/`V2`/`V3` nguyên vẹn.

## 6. Theo dõi branch/commit thực tế

| Task | Branch thực tế | Base SHA | Commit SHA | Kiểm chứng thực tế | PR / Review / Trạng thái |
|---|---|---|---|---|---|
| S3-01 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S3-02 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S3-03 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S3-04 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S3-05 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S3-06 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S3-07 | Chưa ghi nhận | — | — | — | Chưa thực hiện |

## 7. Ranh giới với Sprint 4

Sprint 3 kết thúc khi các `batches` đạt trạng thái `READY` (hoặc `CANCELLED`). Việc gom các lô `READY` lên chuyến xe đa workspace (`trips`, `trip_stops`, `trip_batches`), chọn vận chuyển 3 kịch bản, bố trí xe/tài xế, đẩy GPS qua Kafka + JTS + Redis và xác nhận nhận hàng/nhập kho được triển khai trong [sprint4.md](sprint4.md).
