# Sprint 4 — Gom chuyến 3 kịch bản, GPS Pipeline (Kafka + JTS + Redis) & Nhận hàng/Nhập kho

## 1. Tóm tắt và đầu ra

Triển khai toàn bộ lõi Logistics & Nhận hàng: gom nhiều lô (có thể khác sản phẩm, khác đơn vị, giao cho nhiều workspace) từ **1 điểm lấy / 1 Supplier** lên 1 chuyến xe cho cả `SUPPLIER_ARRANGED` và `BUYER_PICKUP`, chọn đơn vị vận chuyển theo đủ 3 kịch bản (`INTERNAL` tự chạy xe nhà, `DIRECT` mời 3PL, `BIDDING` sàn mở `2A` + đóng sớm `3A` + thu hồi `4B`), bố trí xe & tài xế (`trip_assignments`) theo phân quyền RBAC + ABAC Hybrid (tài xế không cần join workspace), pipeline GPS bất đồng bộ qua Kafka (`gps.telemetry`) + `ProvinceIndex` (JTS 63 tỉnh VN) + chống nhiễu biên giới + Redis latest position, script mô phỏng hành trình GPS, và chốt phiếu nhận hàng có ảnh POD (`5.2`, `7.2`) kèm ghi sổ nhập kho nguyên tử.

Đầu ra chức năng:

- Cập nhật `TripAccessEvaluator` & `AccessQueryRepository`: tách quyền bắt đầu chuyến (`CARRIER_ASSIGNED`) khỏi quyền đẩy GPS (`IN_TRANSIT`), bổ sung quyền xem chuyến của Organizer/Carrier và xử lý đúng trường hợp `1A` tự cung cấp + `BUYER_PICKUP`.
- Module `transport`: `trips`, `trip_stops`, `trip_batches`, `transport_invitations`, `transport_bids` + `transport_bid_revisions`, `transport_awards`, `vehicles`, `trip_assignments`, `trip_events`, API tiếp nhận GPS (`POST /api/v1/trips/{id}/gps`) và `GpsTelemetryConsumer` (Kafka + JTS + Redis).
- Script `scripts/gps-simulator.ps1` (hoặc Python/Java CLI nhỏ): mô phỏng xe chạy tuyến **Lâm Đồng → Đồng Nai → TP.HCM** có ca nhiễu biên giới và ca mất mạng gửi bù offline.
- Module `receiving`: `goods_receipts` + `goods_receipt_files` + `inventory_entries` (nguyên tử 1 transaction, khóa cứng `7.2`, cho phép nhận `= 0` theo `5.2`, tự đóng `trip_stops`/`trips`/`trip_assignments` khi chốt xong lô cuối) và báo cáo tổng lượng đã nhập theo `(workspace_product_id, unit_id)`.

Giới hạn ngoài phạm vi Sprint 4: chưa có giao diện bản đồ Live Map, WebSocket STOMP push tọa độ/mốc tỉnh realtime ra trình duyệt và công bố Public QR Trace (`Sprint 5` — ở Sprint 4 GPS Worker cập nhật Redis + PG và phát sự kiện vào `outbox_events` / event bus nội bộ sẵn cho Sprint 5 nối WebSocket).

> [!CAUTION]
> **2 Ràng buộc kỹ thuật sống còn từ Sprint 0 & Sprint 1 (Cấm quên khi code Sprint 4):**
> 1. **`goods_receipts.creation_transaction_id` (`xid8`):** Cột nội bộ cho PostgreSQL trigger `immutable_receipt_files`. **TUYỆT ĐỐI KHÔNG map cột này vào JPA Entity và không truyền giá trị lúc `INSERT`** — để PostgreSQL tự điền `DEFAULT pg_current_xact_id()`, và bắt buộc chèn ít nhất 1 dòng `goods_receipt_files` (ảnh `image/*` đang `AVAILABLE` thuộc `owner_company_id` của Workspace nhận) **trong cùng transaction** tạo `goods_receipts`!
> 2. **Không cộng trộn khác đơn vị:** Mọi tổng hợp trong `inventory_entries` phải nhóm theo `(workspace_product_id, unit_id)` và hiển thị nhãn *"Tổng lượng đã nhập kho"* (chưa có xuất kho).

Nền tảng & ràng buộc cố định: Java 21, Spring Boot 4.0.10, Jackson 3, PostgreSQL + Flyway (`V1`, `V2`, `V3` đã khóa — **cấm sửa migration cũ**), Hibernate `ddl-auto: validate`, Modular Monolith 4 tầng, DTO `record`, Lombok `@RequiredArgsConstructor`. Không viết test mới; giữ nguyên các test nền đã có.

## 2. Trạng thái và quy ước triển khai

- Trạng thái hiện tại: **Chưa triển khai** (phụ thuộc Sprint 1, 2, 3 đã hoàn tất).
- Branch tích hợp sprint: `feat/sprint-4`.
- Quy trình Git tuân thủ mục 3 của [sprint0.md](sprint0.md).
- Thứ tự khóa chuẩn chống deadlock: `trips (FOR UPDATE)` → `trip_stops` → `batches` → `trip_batches` → `transport_awards` / `trip_assignments`.

## 3. Thứ tự task, branch và commit

| Task | Chức năng | Phụ thuộc | Task branch | Commit đề xuất |
|---|---|---|---|---|
| S4-01 | Hoàn thiện `TripAccessEvaluator` (ABAC 2 cổng) | Sprint 3 | `feat/s4-01-trip-abac-refinement` | `feat(access): separate trip start and transit ABAC checks` |
| S4-02 | Quản lý phương tiện (`vehicles`) | Sprint 1 | `feat/s4-02-vehicles` | `feat(transport): manage normalized company vehicles` |
| S4-03 | Gom chuyến (`trips`, `trip_stops`, `trip_batches`) & Khóa Manifest | S4-01 | `feat/s4-03-trip-manifest` | `feat(transport): create multi-workspace trips and lock manifest` |
| S4-04 | Chọn vận chuyển 3 kịch bản (`INTERNAL`/`DIRECT`/`BIDDING` + `4B`) | S4-03 | `feat/s4-04-transport-selection` | `feat(transport): support internal, direct and open-market bidding` |
| S4-05 | Bố trí & đổi Xe/Tài xế (`trip_assignments`) | S4-02, S4-04 | `feat/s4-05-trip-assignments` | `feat(transport): dispatch and swap vehicles and drivers` |
| S4-06 | Bắt đầu chuyến, Đẩy GPS API & Đến điểm giao | S4-05 | `feat/s4-06-gps-ingestion` | `feat(transport): add trip start, stop arrival and Kafka GPS ingest` |
| S4-07 | GPS Worker (Kafka + JTS 63 tỉnh + Jitter + Redis) & Simulator | S4-06 | `feat/s4-07-gps-worker` | `feat(transport): process GPS telemetry with JTS, dwell filter and Redis` |
| S4-08 | Phiếu nhận hàng (`goods_receipts` + POD) & Nhập kho (`inventory_entries`) | S4-06 | `feat/s4-08-goods-receiving` | `feat(receiving): confirm immutable POD receipts and inventory ledger` |
| S4-09 | Bàn giao Sprint 4 | S4-01 đến S4-08 | `docs/s4-09-handover` | `docs(sprint4): record logistics, GPS and receiving verification` |

## 4. Chi tiết task và tiêu chí nghiệm thu

### S4-01 — Hoàn thiện `TripAccessEvaluator` & `AccessQueryRepository`

**Phạm vi file:** `modules/access/application/TripAccessEvaluator.java`, `modules/access/infrastructure/AccessQueryRepository.java`.

**Công việc:**

- Tách rõ 2 hàm cho tài xế:
  - `canStartTrip(tripId)`: kiểm tra `COMPANY:transport.drive` + đúng `driver_membership_id` đang active (`ended_at IS NULL`) + chuyến đang ở **`CARRIER_ASSIGNED`**.
  - `canDriveTrip(tripId)`: kiểm tra tương tự khi chuyến đang ở **`IN_TRANSIT`** (dùng cho đẩy GPS và đánh dấu đến điểm giao).
- Bổ sung `canViewTripAsParticipant(tripId)` (Organizer / Awarded Carrier / Assigned Driver) phục vụ API xem chi tiết tuyến đầy đủ.
- Bổ sung hỗ trợ trường hợp `1A` (công ty vừa `SUPPLY` vừa `DISTRIBUTION` tự cung cấp và tự lấy `BUYER_PICKUP`): `tripOrganizer` kiểm tra đúng trách nhiệm của các lô trên chuyến hoặc chấp nhận cả `COMPANY:supply_trip.manage` / `COMPANY:pickup_trip.manage` khi `organizer_company_id == pickup_supplier_company_id`.

**Tiêu chí nghiệm thu:**

- Tài xế được phân công bấm bắt đầu chuyến lúc `CARRIER_ASSIGNED` thành công và đẩy GPS lúc `IN_TRANSIT` thành công; tài xế khác cùng công ty vẫn bị chặn `403`.

**Commit gợi ý:** `feat(access): separate trip start and transit ABAC checks`

---

### S4-02 — Quản lý phương tiện (`vehicles`)

**Phạm vi file:** `modules/transport/{api,application,domain,infrastructure}/` (`Vehicle*`).

**Endpoints & Quyền:**

- `GET/POST /api/v1/companies/{companyId}/vehicles`, `PATCH .../vehicles/{vehicleId}` (`@authz.canCompany(#companyId,'COMPANY:vehicle.manage')` — yêu cầu gói `TRANSPORT`).

**Công việc:**

- Chuẩn hóa `plate_number`: `trim()`, viết hoa `Locale.ROOT`, bỏ khoảng trắng và dấu gạch ngang/chấm thừa (VD: `"51C-123.45"` → `"51C12345"`), kiểm tra unique `(company_id, plate_number)` trả `409`.
- Không cho chuyển xe đang chạy chuyến `IN_TRANSIT` sang `INACTIVE` hoặc `MAINTENANCE`.

**Tiêu chí nghiệm thu:**

- Công ty không bật gói `TRANSPORT` không quản lý được xe (`403`); biển số trùng chuẩn hóa trả `409`.

**Commit gợi ý:** `feat(transport): manage normalized company vehicles`

---

### S4-03 — Gom chuyến đa Workspace (`trips`, `trip_stops`, `trip_batches`) & Khóa Manifest

**Phạm vi file:** `modules/transport/{api,application,domain,infrastructure}/` (`Trip*`, `TripStop*`, `TripBatch*`).

**Endpoints & Quyền:**

- `POST /api/v1/trips` (kiểm tra `COMPANY:supply_trip.manage` cho `SUPPLIER_ARRANGED` hoặc `COMPANY:pickup_trip.manage` cho `BUYER_PICKUP`, hỗ trợ `Idempotency-Key`): tạo chuyến `DRAFT` kèm `pickupSupplierCompanyId`, `pickupLocationId`, `selectionMethod`.
- `POST /api/v1/trips/{tripId}/stops` & `POST /api/v1/trips/{tripId}/batches` & `DELETE /api/v1/trips/{tripId}/batches/{tripBatchId}` (`@tripAccess.canManageTrip(#tripId)` — chỉ khi `DRAFT`).
- `POST /api/v1/trips/{tripId}/lock-manifest` (`@tripAccess.canManageTrip(#tripId)`): khóa `DRAFT -> MANIFEST_LOCKED`, chụp cứng `pickup_snapshot` và `destination_snapshot` tại mọi `trip_stops`.
- `POST /api/v1/trips/{tripId}/cancel` (`@tripAccess.canManageTrip(#tripId)`): hủy chuyến trước khi `IN_TRANSIT`, release toàn bộ `trip_batches` (`status='RELEASED', released_at=now()`) và đưa `batches` về `READY`.
- `GET /api/v1/trips/{tripId}` (Organizer/Carrier/Driver xem toàn bộ chuyến) & `GET /api/v1/workspaces/{workspaceId}/trips/{tripId}` (`@tripAccess.canViewTripForWorkspace(#tripId, #workspaceId)` — **Scoped Projection**: chỉ trả đúng `stop` và `trip_batches` của `workspaceId`, ẩn tuyệt đối các stop/lô khác và ẩn `trip_price`).

**Công việc:**

- **Kiểm tra nghiêm ngặt khi thêm `batch` vào chuyến:**
  1. `batch.status == 'READY'` và không có `trip_batches` nào với `released_at IS NULL` (khóa `batches` + bảo vệ `PUQ (batch_id) WHERE released_at IS NULL`).
  2. `batch.supplier_company_id == trip.pickup_supplier_company_id` (đảm bảo nguyên tắc 1 điểm lấy / 1 Supplier).
  3. **Kiểm tra khớp `shipping_responsibility`:**
     - Nếu `order.shipping_responsibility == 'SUPPLIER_ARRANGED'` → bắt buộc `trip.organizer_company_id == batch.supplier_company_id`.
     - Nếu `order.shipping_responsibility == 'BUYER_PICKUP'` → bắt buộc `trip.organizer_company_id == workspace.owner_company_id` của đơn đó (và toàn bộ lô trên chuyến đều thuộc workspace của công ty phân phối này).
  4. `trip_stops.workspace_id == order.workspace_id` (khớp PostgreSQL trigger `trip_batch_scope_guard`).
  5. Chuyển `batches.status = 'ALLOCATED'`.
- Chặn khóa manifest nếu chuyến chưa có ít nhất 1 `trip_stop` và 1 `trip_batch` hiệu lực.

**Tiêu chí nghiệm thu:**

- Một lô không thể xếp lên 2 chuyến đồng thời (`409`); Supplier không gom được lô `BUYER_PICKUP` và Distributor không gom được lô `SUPPLIER_ARRANGED` (`422`); Workspace B xem chuyến không thấy stop/lô của Workspace C và không thấy giá cước.

**Commit gợi ý:** `feat(transport): create multi-workspace trips and lock manifest`

---

### S4-04 — Chọn đơn vị vận chuyển 3 kịch bản (`INTERNAL` / `DIRECT` / `BIDDING` + `4B`)

**Phạm vi file:** `modules/transport/{api,application,domain,infrastructure}/` (`TransportSelection*`, `TransportInvitation*`, `TransportBid*`, `TransportAward*`).

**Endpoints & Quyền:**

- `POST /api/v1/trips/{tripId}/dispatch-internal` (`@tripAccess.canManageTrip(#tripId)`): dùng khi `selection_method = 'INTERNAL'` và `organizer_company_id` **đang bật gói `TRANSPORT`** → đặt `carrier_company_id = organizer_company_id`, chuyển `MANIFEST_LOCKED -> CARRIER_ASSIGNED` ngay (không cần award/giá cước ngoài).
- **Nhánh `DIRECT`:**
  - `POST /api/v1/trips/{tripId}/invitations` (`canManageTrip`, hỗ trợ `Idempotency-Key`): mời 1 công ty `ACTIVE` bật gói `TRANSPORT` với `offeredPrice > 0` (`PUQ (trip_id) WHERE status='PENDING'`), chuyển `MANIFEST_LOCKED -> OPEN_DIRECT`.
  - `POST /api/v1/trips/{tripId}/invitations/{invitationId}/accept|reject` (`COMPANY:transport.bid` của công ty được mời): `accept` tạo `transport_awards(ACTIVE)`, đặt `carrier_company_id`, chuyển `CARRIER_ASSIGNED`.
- **Nhánh `BIDDING` (Sàn vận tải mở `2A`):**
  - `POST /api/v1/trips/{tripId}/open-bidding` (`canManageTrip`): đặt `bidDeadline` tương lai, chuyển `MANIFEST_LOCKED | OPEN_DIRECT -> OPEN_FOR_BIDDING`.
  - `GET /api/v1/transport-market/trips` (`COMPANY:transport.bid` của công ty bật gói `TRANSPORT`): trả các chuyến đang `OPEN_FOR_BIDDING` (ẩn tên siêu thị/đơn giá hàng — chỉ trả tóm tắt điểm lấy, khu vực/tỉnh giao, số điểm giao, tổng `transport_weight_kg`, hạn thầu).
  - `POST /api/v1/trips/{tripId}/bids` & `POST .../bids/withdraw` (`COMPANY:transport.bid`, cấm `actor.companyId == organizer_company_id`): nộp/sửa giá (append revision mới `is_current = true` trước `bid_deadline` theo giờ DB) hoặc rút.
  - `POST /api/v1/trips/{tripId}/close-bidding` (`canManageTrip` — đóng sớm `3A`).
  - `POST /api/v1/trips/{tripId}/award` (`canManageTrip`, hỗ trợ `Idempotency-Key`): khóa `trips (FOR UPDATE)` → chọn 1 bid → tạo `transport_awards(ACTIVE)` + gán `carrier_company_id` + chuyển `CARRIER_ASSIGNED` + ghi `outbox_events("TRANSPORT_AWARDED")`.
- **Thu hồi nhà xe & chọn lại (`4B`):**
  - `POST /api/v1/trips/{tripId}/awards/{awardId}/revoke` (`canManageTrip`, bắt buộc `reason`): chỉ cho khi chuyến đang `CARRIER_ASSIGNED` (chưa `IN_TRANSIT`) → đặt `transport_awards.status = 'REVOKED'`, đóng `trip_assignments` đang mở (`ended_at = now()`), xóa `carrier_company_id = null`, mở lại chuyến về `OPEN_DIRECT` / `OPEN_FOR_BIDDING` / `BIDDING_CLOSED`.

**Tiêu chí nghiệm thu:**

- Cả 3 kịch bản `INTERNAL` (Supplier có xe & Distributor có xe), `DIRECT`, `BIDDING` (sàn mở `2A`) chạy đủ luồng; chọn đồng thời chỉ tạo 1 `transport_awards(ACTIVE)`; thu hồi `4B` hoạt động sạch trước `IN_TRANSIT`.

**Commit gợi ý:** `feat(transport): support internal, direct and open-market bidding`

---

### S4-05 — Bố trí & Đổi Xe/Tài xế (`trip_assignments`)

**Phạm vi file:** `modules/transport/{api,application,domain,infrastructure}/` (`TripAssignment*`).

**Endpoints & Quyền:**

- `POST /api/v1/trips/{tripId}/assignments` (`@tripAccess.canDispatchTrip(#tripId)`): gán hoặc đổi `(vehicleId, driverMembershipId)` khi chuyến đang `CARRIER_ASSIGNED` hoặc `IN_TRANSIT`.

**Công việc:**

- Kiểm tra `vehicleId` thuộc `carrier_company_id` và `status == 'ACTIVE'`.
- Kiểm tra `driverMembershipId` thuộc `carrier_company_id`, `status == 'ACTIVE'`, `left_at IS NULL`, và nhân viên đó có quyền `COMPANY:transport.drive` (**không yêu cầu join workspace**).
- Kiểm tra tổng `transport_weight_kg` của các lô trên chuyến không vượt `vehicle.capacity_kg` (nếu có khai báo).
- **Chống trùng lịch:** Khóa kiểm tra `vehicleId` và `driverMembershipId` không nằm trên bất kỳ chuyến nào khác đang `IN_TRANSIT` (`ended_at IS NULL`).
- Nếu chuyến đã có assignment đang mở (đổi xe/tài xế giữa chuyến): đóng bản ghi cũ (`ended_at = now()`) và tạo bản ghi mới trong cùng transaction; nếu chuyến đang `IN_TRANSIT`, ghi thêm `trip_events(event_type='DRIVER_CHANGED')` → tài xế cũ lập tức mất quyền đẩy GPS ở request kế tiếp!

**Tiêu chí nghiệm thu:**

- 1 tài xế/xe không chạy 2 chuyến `IN_TRANSIT` cùng lúc; đổi tài xế giữa chuyến làm tài xế cũ nhận `403` ngay.

**Commit gợi ý:** `feat(transport): dispatch and swap vehicles and drivers`

---

### S4-06 — Bắt đầu chuyến, Đẩy GPS API & Báo đến điểm giao

**Phạm vi file:** `modules/transport/{api,application,domain,infrastructure}/` (`TripExecutionController`, `TripExecutionService`, `GpsDtos`).

**Endpoints & Quyền:**

- `POST /api/v1/trips/{tripId}/start` (`@tripAccess.canStartTrip(#tripId)`): tài xế bấm **"Đã lấy hàng & Bắt đầu chuyến"** (kèm tọa độ xuất phát tùy chọn) → trong 1 transaction:
  - Kiểm tra xe/tài xế không trùng chuyến `IN_TRANSIT` khác.
  - Chuyển `trips.status = 'IN_TRANSIT'`, `started_at = now()`.
  - Chuyển toàn bộ `trip_batches` hiệu lực sang `LOADED`, `loaded_at = now()`, và `batches.status = 'IN_TRANSIT'`.
  - Ghi `trip_events(event_type='DEPARTED', actor_user_id=actor, area_id=lookupProvince(...))` + `outbox_events("TRIP_STARTED")`.
- `POST /api/v1/trips/{tripId}/gps` (`@tripAccess.canDriveTrip(#tripId)`):
  - Nhận đơn lẻ hoặc batch mảng (tối đa 50 mẫu/request cho trường hợp app offline đồng bộ bù): mỗi mẫu gồm `sampleId (UUID)`, `latitude`, `longitude`, `accuracyMeters`, `occurredAt`.
  - Validate biên WGS84 và `occurredAt` không vượt tương lai quá 5 phút.
  - Gửi trực tiếp sang **Kafka topic `gps.telemetry`** với partition key = `tripId.toString()` và **chờ broker ack** (`get(5, SECONDS)`) trước khi trả **`202 Accepted`** (nếu Kafka lỗi → trả `503 Service Unavailable`, không báo nhận giả).
- `POST /api/v1/trips/{tripId}/stops/{stopId}/arrive` (`@tripAccess.canDriveTrip(#tripId)`): chuyển `trip_stops.status = 'ARRIVED'`, `arrived_at = now()`, ghi `trip_events(event_type='STOP_ARRIVED')` + `outbox_events("TRIP_STOP_ARRIVED")`. **Không tự chốt nhận hàng.**
- `GET /api/v1/trips/{tripId}/latest-position` & `GET /api/v1/workspaces/{workspaceId}/trips/{tripId}/latest-position`: đọc vị trí mới nhất từ Redis `trip:latest:{tripId}` (phía workspace chỉ đọc được khi stop của workspace đó chưa `COMPLETED`, tránh theo dõi xe sau khi đã giao xong phần của mình!).

**Tiêu chí nghiệm thu:**

- Đẩy GPS khi chưa `IN_TRANSIT` hoặc sai tài xế trả `403`; Kafka down không trả `202`; báo đến điểm giao không tự cộng kho.

**Commit gợi ý:** `feat(transport): add trip start, stop arrival and Kafka GPS ingest`

---

### S4-07 — GPS Worker (Kafka + JTS 63 tỉnh + Jitter Filter + Redis) & Route Simulator

**Phạm vi file:** `modules/transport/infrastructure/GpsTelemetryConsumer.java`, `modules/transport/application/GpsProcessingService.java`, `scripts/gps-simulator.ps1`.

**Công việc:**

- **`GpsTelemetryConsumer`** lắng nghe `gps.telemetry` (manual ack per record; lỗi không phục hồi đẩy `gps.telemetry.dlt`):
  1. Bỏ qua nếu chuyến không còn `IN_TRANSIT` hoặc mẫu GPS có `accuracyMeters > 1000` (nhiễu thô).
  2. Tra cứu tỉnh/thành bằng **`ProvinceIndex.lookup(lat, lon)`** (JTS `STRtree` đã dựng từ Sprint 0) → ánh xạ sang `administrative_areas.id` (`boundary_version = 'VN_GBOPEN_LEGACY63'`).
  3. **Cập nhật Redis `trip:latest:{tripId}` (TTL `24 giờ`):** Chỉ ghi đè khi `sample.occurredAt >= currentLatest.occurredAt` (mẫu offline đến muộn không ghi đè vị trí mới hơn).
  4. **Lọc nhiễu biên giới (Jitter/Dwell) bằng state nhỏ trong Redis `trip:area-state:{tripId}`:**
     - Lưu `confirmedAreaCode`, `candidateAreaCode`, `candidateCount`.
     - Chỉ ghi mốc `trip_events(event_type='PROVINCE_ENTERED', source_event_id=sampleId)` vào PostgreSQL khi `province != confirmedAreaCode` và đã xuất hiện **2 mẫu liên tiếp** trong cùng `province` mới (hoặc tỉnh đầu tiên khi mới xuất phát).
     - **Chống trùng khi replay:** `INSERT ... ON CONFLICT (trip_id, source_event_id, event_type) WHERE source_event_id IS NOT NULL DO NOTHING`.
     - **Hỗ trợ đi quay lại tỉnh cũ:** Không đặt unique theo `(trip_id, area_id)`.
     - Nếu Redis tạm lỗi: fallback vẫn tra JTS + ghi `trip_events` an toàn (không làm mất mốc hành trình đã commit trong PG).
  5. Khi có vị trí mới hoặc mốc tỉnh mới: phát sự kiện nội bộ/outbox (`TRIP_LOCATION_UPDATED` / `TRIP_PROVINCE_ENTERED`) sẵn cho WebSocket Sprint 5.
- **Viết `scripts/gps-simulator.ps1`:** Script PowerShell nhận `TripId` và `DriverToken`, tự động gửi chuỗi tọa độ thực tế theo tuyến **Đà Lạt (Lâm Đồng) → Biên Hòa (Đồng Nai) → Thủ Đức (TP.HCM)**, có chèn sẵn: (a) 1 điểm nhiễu biên giới đơn lẻ để chứng minh bị lọc không tạo event rác, (b) 1 gói offline replay đến muộn để chứng minh không ghi đè vị trí mới nhất và không tạo mốc trùng.

**Tiêu chí nghiệm thu:**

- Chạy `gps-simulator.ps1` thấy Redis `trip:latest:{tripId}` cập nhật realtime và PostgreSQL `trip_events` chỉ ghi đúng các mốc đổi tỉnh hợp lệ (không rác từng tọa độ thô, replay không trùng).

**Commit gợi ý:** `feat(transport): process GPS telemetry with JTS, dwell filter and Redis`

---

### S4-08 — Module `receiving`: Xác nhận Nhận hàng (`goods_receipts` + POD) & Sổ Nhập kho (`inventory_entries`)

**Phạm vi file:** `modules/receiving/{api,application,domain,infrastructure}/` (`GoodsReceipt*`, `Inventory*`, `ReceivingController`).

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/batches/{batchId}/receipt` (`@authz.canWorkspace(#workspaceId,'WORKSPACE:receipt.confirm')`, **bắt buộc dùng `Idempotency-Key`**): nhận `receivedQuantity`, `podFileIds` (không rỗng, >= 1 ảnh), `note`.
- `GET /api/v1/workspaces/{workspaceId}/receipts` & `GET .../receipts/{receiptId}` (`WORKSPACE:receipt.confirm` hoặc `WORKSPACE:inventory.view`).
- `GET /api/v1/workspaces/{workspaceId}/inventory/entries` & `GET /api/v1/workspaces/{workspaceId}/inventory/summary` (`@authz.canWorkspace(#workspaceId,'WORKSPACE:inventory.view')`): trả lịch sử nhập và tổng lượng đã nhập kho gom nhóm theo `(workspace_product_id, unit_id)` (**tuyệt đối không cộng trộn khác đơn vị**).

**Công việc (1 ACID Transaction duy nhất):**

1. Khóa `batches (FOR UPDATE)` → kiểm tra lô thuộc `workspaceId`, đang `IN_TRANSIT`, có `trip_batches` hiệu lực (`status = 'LOADED'`, `released_at IS NULL`).
2. Kiểm tra mọi `fileId` trong `podFileIds` qua `StorageService.requireAvailableFile(fileId, workspace.ownerCompanyId, "image/")`.
3. Validate `receivedQuantity` theo `units.allows_fraction` và **`0 <= receivedQuantity <= batches.preparedQuantity`** (`5.2`).
4. **Chèn `goods_receipts` (KHÔNG map/truyền cột `creation_transaction_id` — để PostgreSQL tự điền `DEFAULT pg_current_xact_id()`!)** với `expected_quantity = batches.prepared_quantity`.
5. **Chèn `goods_receipt_files` ngay trong cùng transaction đó** (bắt buộc để vượt qua deferred constraint trigger `receipt_pod_guard` và khóa bất biến bằng `immutable_receipt_files`!).
6. Nếu **`receivedQuantity > 0`**: chèn 1 dòng `inventory_entries` (`UNIQUE (receipt_id)`). Nếu **`receivedQuantity == 0`** (từ chối nhận toàn bộ lô hỏng): không chèn `inventory_entries`.
7. Cập nhật:
   - `trip_batches`: `status = 'DELIVERED', unloaded_at = now()`.
   - `batches`: `status = receivedQuantity > 0 ? 'RECEIVED' : 'REJECTED_ON_DELIVERY'`.
   - `supply_orders`: `status = 'COMPLETED'`.
   - Nếu toàn bộ `trip_batches` tại `stop_id` đã `DELIVERED` → chuyển `trip_stops`: `status = 'COMPLETED', completed_at = now()`, ghi `outbox_events("TRIP_STOP_COMPLETED")`.
   - Nếu toàn bộ `trip_stops` của chuyến đã `COMPLETED` → chuyển `trips`: `status = 'COMPLETED', completed_at = now()`, đóng `trip_assignments` (`ended_at = now()`), ghi `trip_events('COMPLETED')` + `outbox_events("TRIP_COMPLETED")`.
8. Ghi `audit_logs` + `outbox_events(topic="domain.events", eventType="GOODS_RECEIVED")`.
- **Không tạo API `PUT/PATCH/DELETE`** cho `goods_receipts` (khóa cứng `7.2`, đồng bộ với trigger `immutable_goods_receipts`).

**Tiêu chí nghiệm thu:**

- Nhận `98 / 100 kg` có ảnh POD → `goods_receipts` lưu chênh lệch 2kg, `inventory_entries` cộng đúng `98 kg`; gửi lặp cùng `Idempotency-Key` không cộng lặp.
- Nhận `0 / 50 kg` có ảnh POD → lưu phiếu nhận, không tạo dòng `0` trong `inventory_entries`, lô thành `REJECTED_ON_DELIVERY`.
- Thiếu ảnh POD hoặc dùng ảnh công ty khác bị chặn `422`.

**Commit gợi ý:** `feat(receiving): confirm immutable POD receipts and inventory ledger`

---

### S4-09 — Bàn giao Sprint 4

**Phạm vi file:** `docs/sprint4.md`.

**Công việc:**

- Build sạch với `-Dmaven.test.skip=true`, chạy backend + `gps-simulator.ps1`, xác minh toàn bộ luồng từ gom chuyến 3 kịch bản → GPS → chốt nhận hàng → sổ nhập kho, ghi bằng chứng thực tế theo ngày vào `docs/sprint4.md`.

**Commit gợi ý:** `docs(sprint4): record logistics, GPS and receiving verification`

---

## 5. Checkpoint và Gate tích hợp

### Checkpoint A — Sau S4-05
- Gom chuyến đa workspace, khóa manifest, đủ 3 kịch bản vận chuyển (`INTERNAL`, `DIRECT`, `BIDDING` sàn mở `2A`), thu hồi `4B` và bố trí/đổi xe tài xế chạy trơn tru.

### Checkpoint B — Sau S4-07
- `gps-simulator.ps1` chạy qua Kafka → Worker JTS → Redis `trip:latest` + PG `trip_events` đúng mốc tỉnh, lọc jitter thành công, replay không trùng.

### Checkpoint C — Trước tích hợp `main` (Sau S4-09)
- Chốt `goods_receipts` có POD vượt qua toàn bộ trigger `V1` (`receipt_pod_guard`, `immutable_receipt_files`, `inventory_receipt_guard`) mà không lỗi Hibernate `validate`; sổ nhập kho chính xác và không cộng trộn đơn vị.
- `V1`/`V2`/`V3` không đổi checksum.

## 6. Theo dõi branch/commit thực tế

| Task | Branch thực tế | Base SHA | Commit SHA | Kiểm chứng thực tế | PR / Review / Trạng thái |
|---|---|---|---|---|---|
| S4-01 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-02 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-03 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-04 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-05 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-06 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-07 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-08 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S4-09 | Chưa ghi nhận | — | — | — | Chưa thực hiện |

## 7. Ranh giới với Sprint 5

Sprint 4 kết thúc khi lô hàng đã chốt `goods_receipts` và sổ nhập kho, đồng thời hành trình vận chuyển đã được ghi nhận trong `trip_events` & Redis. Việc công bố mã QR công khai (`trace_publications`), cache Redis + tự xóa cache khi đổi tên (`6.2`), hộp thông báo (`notifications`), đẩy WebSocket STOMP Scoped Topics và 3 trang Micro-Demo UI thuộc [sprint5.md](sprint5.md).
