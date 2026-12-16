# Sprint 2 — Danh mục, Sản xuất, Nhật ký, Lưu trữ MinIO/R2 & Chứng nhận AI

## 1. Tóm tắt và đầu ra

Hoàn thiện toàn bộ chuỗi dữ liệu "Đầu vào & Minh chứng chất lượng" trước khi bước sang luồng đặt hàng/đấu thầu ở Sprint 3: quản lý đơn vị tính, địa điểm kho/nông trại, danh mục sản phẩm nguồn và sản phẩm workspace, mapping sản phẩm (hỗ trợ tự cung cấp nội bộ `1A`), chu kỳ sản xuất, mẫu hoạt động tự cấu hình nhiều phiên bản, nhật ký sản xuất có quy trình duyệt/đính chính, upload file an toàn qua MinIO/R2 Presigned URL và trích xuất PDF chứng nhận bất đồng bộ bằng Anthropic Claude API qua Kafka.

Đầu ra chức năng:

- Dọn 3 điểm review kỹ thuật từ Sprint 1 (`OutboxPoller` `LIMIT 1`, `AuthSessionRepository.revokeFamily` giữ lịch sử `ROTATED`, bổ sung `reactivate` công ty bị `SUSPENDED` trong workspace).
- Module `catalog`: đơn vị tính (`units`), địa điểm (`locations`), sản phẩm nguồn (`supplier_products`), sản phẩm workspace (`workspace_products`) và mapping (`product_mappings`, hỗ trợ `1A`).
- Module `production`: chu kỳ sản xuất (`production_cycles`), mẫu hoạt động tự cấu hình có versioning (`activity_types`, `activity_type_versions` + validator JSON 1 cấp), nhật ký sản xuất có revision, duyệt/tự duyệt và đính chính (`production_journals`, `production_journal_revisions`, `journal_revision_files`).
- Module `storage`: quy trình Presigned PUT URL + `HEAD` verify đối tượng trên MinIO local (tương thích Cloudflare R2 qua `.env`), quản lý bảng `files` và cấp Presigned GET URL ngắn hạn theo quyền tenant.
- Module `certification`: tác vụ AI đọc PDF (`document_extraction_jobs`), Kafka consumer `ai.extraction` + deduplication `processed_events` + adapter `PdfExtractorClient` (Anthropic Claude API) + retry/DLT (`ai.extraction.dlt`), quy trình nộp/duyệt/thu hồi chứng nhận (`certificates`, `certificate_revisions`).

Giới hạn ngoài phạm vi Sprint 2: chưa triển khai đơn cung cấp, đấu thầu, tạo lô (`Sprint 3`), gom chuyến/GPS/nhập kho (`Sprint 4`), công bố Public QR/WebSocket đẩy kết quả AI ra trình duyệt (`Sprint 5` — ở Sprint 2 kết quả AI được lưu vào `document_extraction_jobs` để poll qua REST và phát sự kiện ra `outbox_events` sẵn cho Sprint 5 tiêu thụ).

Nền tảng & ràng buộc cố định: Java 21, Spring Boot 4.0.10, Jackson 3 (`tools.jackson.databind.*`), PostgreSQL + Flyway (`V1`, `V2`, `V3` đã khóa — **cấm sửa migration cũ**), Hibernate `ddl-auto: validate`, `open-in-view: false`, Modular Monolith 4 tầng (`api`, `application`, `domain`, `infrastructure`), DTO `record`, Lombok `@RequiredArgsConstructor`, tái sử dụng `AuditLogService`, `OutboxService`, `IdempotencyService`, `@authz`. Không viết test mới; giữ nguyên các test nền đã có.

## 2. Trạng thái và quy ước triển khai

- Trạng thái hiện tại: **Chưa triển khai** (kế hoạch đã chốt, sẵn sàng bắt tay code sau khi Sprint 1 được tích hợp sạch).
- Branch tích hợp sprint: `feat/sprint-2` (tạo từ `main` sau khi merge `feat/sprint-1`).
- Quy trình Git (branch task, stage theo hunk, review, merge `--no-ff`, cấm `git add .` khi trộn task) tuân thủ mục 3 của [sprint0.md](sprint0.md).
- Quy tắc ranh giới module: không inject `Repository` nghiệp vụ chéo giữa `catalog`, `production`, `storage`, `certification`; các thao tác kiểm tra tài nguyên từ module khác (VD: kiểm tra file `AVAILABLE` thuộc đúng công ty) đi qua Application Service công khai (`StorageService`, `CatalogQueryService`).

## 3. Thứ tự task, branch và commit

| Task | Chức năng | Phụ thuộc | Task branch | Commit đề xuất |
|---|---|---|---|---|
| S2-01 | Dọn 3 điểm review Sprint 1 | Sprint 1 | `fix/s2-01-sprint1-review-cleanup` | `fix(platform): tighten outbox claim, family revocation and workspace reactivation` |
| S2-02 | Đơn vị tính & Địa điểm (`locations`) | S2-01 | `feat/s2-02-units-locations` | `feat(catalog): manage units and scoped company/workspace locations` |
| S2-03 | Danh mục sản phẩm & đổi tên outbox | S2-02 | `feat/s2-03-products` | `feat(catalog): manage supplier and workspace product catalogs` |
| S2-04 | Product Mapping (hỗ trợ `1A`) | S2-03 | `feat/s2-04-product-mappings` | `feat(catalog): add product mapping workflow with internal supply support` |
| S2-05 | Storage Presigned PUT/HEAD/GET (MinIO/R2) | S2-01 | `feat/s2-05-object-storage` | `feat(storage): add S3 presigned upload verification and tenant download` |
| S2-06 | Chu kỳ sản xuất (`production_cycles`) | S2-03 | `feat/s2-06-production-cycles` | `feat(production): manage supplier production cycles` |
| S2-07 | Mẫu hoạt động & JSON Schema validator | S2-06 | `feat/s2-07-activity-templates` | `feat(production): add versioned activity types and flat schema validation` |
| S2-08 | Nhật ký sản xuất, Revision & Đính chính | S2-05, S2-07 | `feat/s2-08-production-journals` | `feat(production): implement versioned production journals and amendments` |
| S2-09 | Chứng nhận & Revision (nhập tay + duyệt) | S2-05 | `feat/s2-09-certificates` | `feat(certification): manage versioned certificates and revocation` |
| S2-10 | AI PDF Worker (Kafka + Anthropic + DLT) | S2-05, S2-09 | `feat/s2-10-ai-pdf-extraction` | `feat(certification): extract certificate metadata asynchronously via Anthropic` |
| S2-11 | Bàn giao Sprint 2 | S2-01 đến S2-10 | `docs/s2-11-handover` | `docs(sprint2): record implementation flows and verification evidence` |

## 4. Chi tiết task và tiêu chí nghiệm thu

### S2-01 — Dọn 3 điểm review kỹ thuật sau Sprint 1

**Phạm vi file:** `shared/outbox/OutboxPoller.java`, `modules/identity/infrastructure/AuthSessionRepository.java`, `modules/workspace/{api,application,infrastructure}/`.

**Công việc:**

- Đổi query trong `OutboxPoller` từ `LIMIT 50 FOR UPDATE SKIP LOCKED` sang `LIMIT 1 FOR UPDATE SKIP LOCKED` vì mỗi vòng lặp chỉ xử lý 1 bản ghi.
- Thêm `and revoked_at is null` vào `AuthSessionRepository.revokeFamily` để giữ nguyên dấu vết `ROTATED` của các phiên đã rotate trước khi xảy ra reuse.
- Bổ sung endpoint `POST /api/v1/workspaces/{workspaceId}/companies/{workspaceCompanyId}/reactivate` (`@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')`) mở lại công ty đối tác đang `SUSPENDED` về `ACTIVE` (ghi `audit_logs`, cấm mở trực tiếp trạng thái `LEFT`).

**Tiêu chí nghiệm thu:**

- Không đổi schema hay API cũ; đối tác bị `SUSPENDED` mở khóa lại được trực tiếp và hoạt động lại ngay với ceiling cũ.

**Commit gợi ý:** `fix(platform): tighten outbox claim, family revocation and workspace reactivation`

---

### S2-02 — Đơn vị tính (`units`) & Địa điểm (`locations`)

**Phạm vi file:** `modules/catalog/{api,application,domain,infrastructure}/` (`Unit*`, `Location*`).

**Endpoints & Quyền:**

- `GET /api/v1/units` (`isAuthenticated()`): liệt kê đơn vị đang active.
- `POST /api/v1/units`, `PATCH /api/v1/units/{unitId}` (`@authz.canSystem('SYSTEM:unit.manage')`): tạo mới hoặc đổi trạng thái `is_active` (không cho sửa `code` hoặc `allows_fraction` của đơn vị đã dùng).
- `GET/POST /api/v1/companies/{companyId}/locations`, `PATCH /api/v1/companies/{companyId}/locations/{locationId}` (`@authz.isCompanyMember` cho GET; `@authz.canCompany(#companyId,'COMPANY:profile.manage')` cho POST/PATCH).

**Công việc:**

- Khi tạo/sửa `locations`: nếu truyền `workspaceId` thì phải kiểm tra `workspace` thuộc sở hữu của đúng `companyId` (`workspaces.owner_company_id == companyId`).
- Validate cặp tọa độ: hoặc cả `latitude` & `longitude` đều có và nằm trong `[-90,90]` / `[-180,180]`, hoặc cả hai cùng `null`.
- Cung cấp hàm Application Service `CatalogService.validateQuantityForUnit(unitId, quantity)` kiểm tra số nguyên khi `allows_fraction = false` (dùng lại ở Sprint 3–4).

**Tiêu chí nghiệm thu:**

- Không tạo được địa điểm trỏ sang workspace của công ty khác; tọa độ thiếu 1 chiều bị chặn `400/422`; ghi `audit_logs`.

**Commit gợi ý:** `feat(catalog): manage units and scoped company/workspace locations`

---

### S2-03 — Danh mục sản phẩm (`supplier_products`, `workspace_products`)

**Phạm vi file:** `modules/catalog/{api,application,domain,infrastructure}/` (`SupplierProduct*`, `WorkspaceProduct*`).

**Endpoints & Quyền:**

- Supplier Products: `GET/POST /api/v1/companies/{companyId}/supplier-products`, `PATCH .../supplier-products/{productId}` (`GET`: member công ty; ghi: `@authz.canCompany(#companyId,'COMPANY:supplier_product.manage')` — yêu cầu gói `SUPPLY`).
- Workspace Products: `GET/POST /api/v1/workspaces/{workspaceId}/products`, `PATCH .../products/{productId}` (`GET`: thành viên công ty đang `ACTIVE` trong workspace; ghi: `@authz.canWorkspace(#workspaceId,'WORKSPACE:product.manage')`).

**Công việc:**

- Chuẩn hóa `code` (trim, uppercase), kiểm tra trùng `(company_id, code)` và `(workspace_id, code)` trả `409`.
- Không cho đổi `unit_id` của `workspace_products` nếu sản phẩm đã có `supply_orders` phát sinh.
- **Phục vụ quy tắc `6.2` (QR hiển thị tên mới nhất):** Khi đổi `name` của `supplier_products` hoặc `workspace_products`, ghi `outbox_events(topic="domain.events", eventType="SUPPLIER_PRODUCT_RENAMED" | "WORKSPACE_PRODUCT_RENAMED")` trong cùng transaction + `audit_logs`.

**Tiêu chí nghiệm thu:**

- Công ty không bật gói `SUPPLY` không tạo được `supplier_products` (`403`); đổi tên sản phẩm sinh outbox event hợp lệ.

**Commit gợi ý:** `feat(catalog): manage supplier and workspace product catalogs`

---

### S2-04 — Product Mapping (hỗ trợ tự cung cấp nội bộ `1A`)

**Phạm vi file:** `modules/catalog/{api,application,domain,infrastructure}/` (`ProductMapping*`).

**Endpoints & Quyền:**

- `POST /api/v1/workspaces/{workspaceId}/product-mappings` (`@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.request')`): Supplier đề nghị map `supplierProductId` của chính công ty mình vào `workspaceProductId` thuộc `workspaceId`.
- `GET /api/v1/workspaces/{workspaceId}/product-mappings` (Host thấy toàn bộ của workspace; Supplier chỉ thấy mapping thuộc công ty mình).
- `POST /api/v1/workspaces/{workspaceId}/product-mappings/{mappingId}/approve|reject|disable` (`@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.approve')`).

**Công việc:**

- Kiểm tra `supplier_products.company_id == actor.companyId` và `status == 'ACTIVE'`, `workspace_products.workspace_id == workspaceId` và `status == 'ACTIVE'`.
- **Hỗ trợ `1A`:** Công ty chủ Workspace (khi bật cả `DISTRIBUTION` + `SUPPLY` và có đủ quyền) được phép tạo mapping từ `supplier_products` của chính mình vào `workspace_products` của mình và tự duyệt (`APPROVED`).
- Khi đề nghị lại mapping từng bị `REJECTED` hoặc `DISABLED`: cập nhật lại dòng hiện có về `PENDING` (do `UQ (supplier_product_id, workspace_product_id)`) và ghi rõ lịch sử vào `audit_logs`.
- Ngừng mapping (`DISABLED`) không ảnh hưởng đơn/lô cũ.

**Tiêu chí nghiệm thu:**

- Không map chéo sản phẩm công ty khác; mapping `APPROVED` ghi đúng `approved_by`, `approved_at` (khớp FK `V3`); không tự quy đổi đơn vị.

**Commit gợi ý:** `feat(catalog): add product mapping workflow with internal supply support`

---

### S2-05 — Module `storage`: Presigned Upload, `HEAD` Verify & Tenant Download

**Phạm vi file:** `modules/storage/{api,application,domain,infrastructure}/` (`FileObject*`, `StorageService`, `StorageController`).

**Endpoints & Quyền:**

- `POST /api/v1/companies/{companyId}/files/presign-upload` (`@authz.isCompanyMember(#companyId)`): tạo bản ghi `files(status='PENDING')` và trả về Presigned PUT URL (hết hạn 10 phút) + `fileId`.
- `POST /api/v1/companies/{companyId}/files/{fileId}/verify` (`@authz.isCompanyMember(#companyId)`): gọi `S3Client.headObject` kiểm tra đối tượng thực sự tồn tại trên MinIO/R2, dung lượng & MIME khớp khai báo → cập nhật `status='AVAILABLE'`, `checksum=eTag`, `verified_at=now()`.
- `GET /api/v1/companies/{companyId}/files/{fileId}/download-url` (`@authz.isCompanyMember(#companyId)`): sinh Presigned GET URL ngắn hạn (5 phút), **không lưu signed URL vào DB**.

**Công việc:**

- Validate giới hạn ngay khi presign:
  - Ảnh (`image/jpeg`, `image/png`, `image/webp`): `<= 5 MB`.
  - PDF (`application/pdf`): `<= 10 MB`.
  - Chặn mọi MIME khác (`422`).
- Sinh `object_key` hoàn toàn phía server theo mẫu `companies/{companyId}/{yyyy}/{MM}/{fileId}-{sanitizedFilename}` — client tuyệt đối không tự truyền `object_key`.
- Khi `verify`: đọc `contentLength` và `contentType` từ `HeadObjectResponse`; nếu sai lệch vượt quá giới hạn hoặc không tồn tại trên MinIO/R2 → chuyển `REJECTED` hoặc trả `422`, tuyệt đối không đánh dấu `AVAILABLE`.
- Cung cấp API nội bộ `StorageService.requireAvailableFile(fileId, ownerCompanyId, allowedMimePrefix)` và `StorageService.readBytes(fileId)` cho `production`, `certification` và `receiving` (Sprint 4).

**Tiêu chí nghiệm thu:**

- Upload thật lên MinIO local bằng Presigned PUT URL thành công; `verify` kiểm tra được object thật; file của công ty A không bị công ty B truy cập hoặc gắn vào chứng từ (`403/404`).

**Commit gợi ý:** `feat(storage): add S3 presigned upload verification and tenant download`

---

### S2-06 — Chu kỳ sản xuất (`production_cycles`)

**Phạm vi file:** `modules/production/{api,application,domain,infrastructure}/` (`ProductionCycle*`).

**Endpoints & Quyền:**

- `POST/GET /api/v1/companies/{companyId}/production-cycles`, `PATCH .../production-cycles/{cycleId}` (`GET`: member công ty; ghi: `@authz.canCompany(#companyId,'COMPANY:cycle.manage')` — yêu cầu gói `SUPPLY`).

**Công việc:**

- Kiểm tra `supplier_product_id` thuộc đúng `companyId` và đang `ACTIVE`; nếu có `location_id` thì phải thuộc đúng `companyId`.
- Kiểm tra `production_type` thuộc 4 giá trị `CROP | LIVESTOCK | AQUACULTURE | PACKAGING_BATCH`; `ended_on >= started_on`.
- Hỗ trợ chuyển trạng thái `ACTIVE -> COMPLETED | CANCELLED` (khóa bằng `version` optimistic lock + ghi `audit_logs`).

**Tiêu chí nghiệm thu:**

- Không gắn được sản phẩm hoặc địa điểm của công ty khác; 1 chu kỳ sẵn sàng liên kết nhiều lô ở Sprint 3.

**Commit gợi ý:** `feat(production): manage supplier production cycles`

---

### S2-07 — Mẫu hoạt động tự cấu hình (`activity_types`, `activity_type_versions`)

**Phạm vi file:** `modules/production/{api,application,domain,infrastructure}/` (`ActivityType*`, `FieldSchemaValidator`).

**Endpoints & Quyền:**

- `POST/GET /api/v1/companies/{companyId}/activity-types`, `PATCH .../activity-types/{activityTypeId}` (`@authz.canCompany(#companyId,'COMPANY:cycle.manage')`).
- `POST/GET /api/v1/companies/{companyId}/activity-types/{activityTypeId}/versions` (`@authz.canCompany(#companyId,'COMPANY:cycle.manage')`): tạo `version_number = max + 1` bất biến.

**Công việc:**

- Thiết kế `FieldSchemaValidator` kiểm tra định nghĩa `field_schema` (`jsonb`) phẳng 1 cấp:
  - Tối đa **20 trường**; mỗi trường gồm `key` (`[a-z][a-z0-9_]{0,49}`), `label`, `type` (`string | number | date | boolean | enum`), `required`, và `options` (bắt buộc khi `type = enum`).
  - Không cho object/array lồng nhiều cấp.
- Phiên bản mẫu đã tạo là **bất biến** (không có API `PUT/PATCH` sửa `field_schema` của version cũ — muốn đổi phải tạo version mới).
- Viết hàm `FieldSchemaValidator.validateData(fieldSchema, dataJson)` kiểm tra đủ trường `required`, đúng kiểu dữ liệu, không nhận key lạ ngoài schema.

**Tiêu chí nghiệm thu:**

- Tạo được v1 và v2 của cùng 1 `activity_type`; `data` sai kiểu hoặc thiếu trường bắt buộc trả `422` chi tiết; sửa mẫu v2 không ảnh hưởng nhật ký dùng v1.

**Commit gợi ý:** `feat(production): add versioned activity types and flat schema validation`

---

### S2-08 — Nhật ký sản xuất, Revision, Tự duyệt & Đính chính (`production_journals`)

**Phạm vi file:** `modules/production/{api,application,domain,infrastructure}/` (`ProductionJournal*`, `JournalController`).

**Endpoints & Quyền:**

- `POST /api/v1/companies/{companyId}/production-cycles/{cycleId}/journals` (`COMPANY:journal.submit`): tạo `production_journals` + `revision_number = 1` (`DRAFT` hoặc `SUBMITTED`), kèm danh sách `fileIds` minh chứng (tùy chọn, đã `AVAILABLE` thuộc `companyId`).
- `GET /api/v1/companies/{companyId}/production-cycles/{cycleId}/journals` (trả danh sách nhật ký kèm revision mới nhất & revision đang công bố `is_published = true`).
- `POST /api/v1/companies/{companyId}/journals/{journalId}/revisions` (`COMPANY:journal.submit`): tạo revision mới (đính chính sau khi đã duyệt bắt buộc có `amendmentReason`; sửa sau khi bị `REJECTED` tăng `revision_number`).
- `POST /api/v1/companies/{companyId}/journals/{journalId}/revisions/{revisionId}/submit` (`COMPANY:journal.submit`): `DRAFT -> SUBMITTED`.
- `POST /api/v1/companies/{companyId}/journals/{journalId}/revisions/{revisionId}/approve|reject` (`COMPANY:journal.approve`).

**Công việc:**

- Kiểm tra `activity_type_version_id` phải thuộc `activity_types` của **chính `companyId`** và `data` vượt qua `FieldSchemaValidator.validateData`.
- **Không sửa bản đã duyệt:** Khi `approve` một revision mới: khóa `production_journals` (`FOR UPDATE`), đặt `is_published = false` cho revision công bố cũ (nếu có), rồi đặt `status = 'APPROVED', is_published = true, reviewed_by, reviewed_at` cho revision mới trong cùng transaction (bảo vệ bằng `PUQ (journal_id) WHERE is_published = true` — không Circular FK).
- **Cho phép tự duyệt:** Người có cả `COMPANY:journal.submit` và `COMPANY:journal.approve` được tự duyệt, vẫn ghi đầy đủ `submitted_by`, `reviewed_by`, `audit_logs`.

**Tiêu chí nghiệm thu:**

- Không thể công bố bản chưa `APPROVED`; bản đã duyệt giữ nguyên lịch sử khi tạo bản đính chính v2; file minh chứng thuộc công ty khác bị từ chối.

**Commit gợi ý:** `feat(production): implement versioned production journals and amendments`

---

### S2-09 — Chứng nhận & Revision (`certificates`, `certificate_revisions`)

**Phạm vi file:** `modules/certification/{api,application,domain,infrastructure}/` (`Certificate*`).

**Endpoints & Quyền:**

- `POST /api/v1/companies/{companyId}/certificates` (`COMPANY:certificate.submit`): tạo `certificates` + `certificate_revisions` v1 (`DRAFT` hoặc `SUBMITTED`) gắn `fileId` đã `AVAILABLE` thuộc `companyId`.
- `GET /api/v1/companies/{companyId}/certificates` (trả chứng nhận kèm revision đang công bố và cờ tính động `currentlyValid` dựa theo `valid_from`..`valid_until` với ngày hiện tại).
- `POST .../certificates/{certId}/revisions` (`COMPANY:certificate.submit`): tạo revision mới khi sửa/gia hạn.
- `POST .../certificates/{certId}/revisions/{revId}/submit` (`COMPANY:certificate.submit`).
- `POST .../certificates/{certId}/revisions/{revId}/approve|reject` (`COMPANY:certificate.approve`): duyệt bật `is_published = true` (gỡ bản cũ trong cùng transaction; cho phép tự duyệt nếu đủ 2 quyền).
- `POST .../certificates/{certId}/revoke` (`COMPANY:certificate.approve`): thu hồi chứng nhận (`status = 'REVOKED'`, bắt buộc `revocationReason`), ghi `outbox_events(topic="domain.events", eventType="CERTIFICATE_REVOKED")` để Sprint 5 xóa cache QR.

**Công việc:**

- Hỗ trợ `valid_until = null` (chứng nhận vô thời hạn); nếu có thì `valid_until >= valid_from`.
- Số chứng nhận (`number`) tùy chọn.
- Hết hạn luôn tính động theo ngày thực tế, không dùng cờ cứng.

**Tiêu chí nghiệm thu:**

- Người dùng nhập tay hoàn chỉnh luồng tạo → nộp → duyệt → thu hồi chứng nhận kể cả khi không dùng AI; thu hồi sinh outbox event.

**Commit gợi ý:** `feat(certification): manage versioned certificates and revocation`

---

### S2-10 — AI Trích xuất PDF Chứng nhận bất đồng bộ (Kafka + Anthropic Claude API)

**Phạm vi file:** `modules/certification/{api,application,domain,infrastructure}/` (`DocumentExtraction*`, `PdfExtractorClient`, `AnthropicPdfExtractorClient`, `AiExtractionConsumer`), `config/AnthropicProperties.java`, `application.yaml`, `.env.example`.

**Endpoints & Quyền:**

- `POST /api/v1/companies/{companyId}/certificates/extract-jobs` (`COMPANY:certificate.submit`): nhận `fileId` (phải là `application/pdf` đang `AVAILABLE` thuộc `companyId`), tạo `document_extraction_jobs(status='QUEUED')` + `outbox_events(topic="ai.extraction", eventType="CERTIFICATE_PDF_EXTRACTION_REQUESTED")` trong 1 transaction → trả `202 Accepted` kèm `jobId`.
- `GET /api/v1/companies/{companyId}/certificates/extract-jobs/{jobId}` (`COMPANY:certificate.submit`): đọc trạng thái `QUEUED | PROCESSING | COMPLETED | FAILED`, `result` gợi ý hoặc `errorCode`.

**Công việc:**

- Cấu hình `AnthropicProperties` (`app.ai.anthropic.api-key`, `model=claude-haiku-4-5-20251001`, `base-url=https://api.anthropic.com`, `timeout=PT30S`). Không hardcode key.
- Thiết kế interface `PdfExtractorClient` với implementation `AnthropicPdfExtractorClient` dùng Spring `RestClient` gửi PDF dạng base64 tới `/v1/messages` (`anthropic-version: 2023-06-01`), parse & validate nghiêm ngặt JSON trả về (`number`, `name`, `issuer`, `scopeDescription`, `validFrom`, `validUntil` dạng `YYYY-MM-DD`).
- **Kafka Consumer (`AiExtractionConsumer` lắng nghe `ai.extraction`):**
  - Đọc `eventId` từ envelope → kiểm tra/chèn `processed_events(consumer_name='ai-extraction-worker', event_id)` chống xử lý trùng.
  - Cập nhật job `PROCESSING`, tăng `attempt_count`, tải PDF từ `StorageService.readBytes(fileId)`, gọi `PdfExtractorClient`.
  - Thành công: lưu JSON đã validate vào `result`, cập nhật `COMPLETED`, ghi `outbox_events(topic="domain.events", eventType="AI_EXTRACTION_COMPLETED")` (sẵn cho Sprint 5 đẩy WebSocket).
  - Lỗi tạm thời/timeout: retry tối đa **3 lần** theo backoff; vượt 3 lần → cập nhật job `FAILED` với `error_code` an toàn (không lưu API key/raw stack trace), đẩy message sang `ai.extraction.dlt`, ghi `outbox_events("AI_EXTRACTION_FAILED")`.
- **Quy tắc an toàn:** AI chỉ lưu gợi ý vào `document_extraction_jobs.result`, **tuyệt đối không tự tạo hay tự đặt `APPROVED`** cho `certificate_revisions`.

**Tiêu chí nghiệm thu:**

- Upload PDF lên MinIO → gọi extract job → `OutboxPoller` đẩy sang `ai.extraction` → Consumer gọi Anthropic trả JSON gợi ý; nếu API key rỗng hoặc Anthropic lỗi thì job chuyển `FAILED` an toàn và đẩy DLT sau 3 lần thử, người dùng vẫn nhập tay bình thường.

**Commit gợi ý:**
- `feat(certification): add Anthropic PDF extractor client and extraction jobs`
- `feat(certification): consume ai.extraction topic with dedup and DLT`

---

### S2-11 — Kiểm chứng thủ công & Bàn giao Sprint 2

**Phạm vi file:** `docs/sprint2.md` (cập nhật phần 6 và phụ lục bằng chứng theo ngày).

**Công việc:**

- Build bằng `./mvnw.cmd -B '-Dmaven.test.skip=true' package`, chạy `./mvnw.cmd spring-boot:run`, rà soát Swagger UI đủ 4 nhóm API mới (`Catalog`, `Production`, `Storage`, `Certification`).
- Ghi nhận bằng chứng thực tế theo ngày vào phụ lục tài liệu (không sửa `README.md` bằng báo cáo từng sprint).

**Commit gợi ý:** `docs(sprint2): record implementation flows and verification evidence`

---

## 5. Checkpoint và Gate tích hợp

### Checkpoint A — Sau S2-05
- Catalog (`units`, `locations`, `products`, `mappings`) và Storage Presigned MinIO/R2 build và chạy thông; đổi tên sản phẩm phát outbox event; file upload thật lên bucket private và `verify` thành công.

### Checkpoint B — Sau S2-08
- Tạo chu kỳ, mẫu v1/v2, nộp nhật ký, tự duyệt, đính chính v2 không làm hỏng v1; schema validator chặn đúng dữ liệu sai kiểu.

### Checkpoint C — Trước tích hợp `main` (Sau S2-11)
- Luồng AI PDF chạy qua `OutboxPoller` → `ai.extraction` → Anthropic → `COMPLETED` (và `FAILED` + `ai.extraction.dlt` khi lỗi); chứng nhận nhập tay hoạt động độc lập.
- `V1`/`V2`/`V3` không đổi checksum; Hibernate `ddl-auto: validate` sạch; không lộ `ANTHROPIC_API_KEY` hay secret MinIO vào code/log/diff.

## 6. Theo dõi branch/commit thực tế

Điền sau khi thực hiện từng task branch và review; không bịa trước SHA.

| Task | Branch thực tế | Base SHA | Commit SHA | Kiểm chứng thực tế | PR / Review / Trạng thái |
|---|---|---|---|---|---|
| S2-01 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-02 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-03 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-04 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-05 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-06 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-07 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-08 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-09 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-10 | Chưa ghi nhận | — | — | — | Chưa thực hiện |
| S2-11 | Chưa ghi nhận | — | — | — | Chưa thực hiện |

## 7. Ranh giới với Sprint 3

Sprint 2 chỉ dừng ở việc chuẩn bị danh mục, mapping `APPROVED`, chu kỳ sản xuất có nhật ký và chứng nhận đã công bố. Việc tạo đơn mua (`supply_orders`), mời/đấu thầu (`supply_invitations`, `supply_bids`), chọn/thu hồi đối tác (`supply_awards`), tạo lô (`batches`) và gắn chứng nhận vào lô (`batch_certificates`) được triển khai trong [sprint3.md](sprint3.md).
