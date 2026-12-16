# Supply Trace Backend

Backend quản lý tài khoản, doanh nghiệp và không gian cộng tác cho hệ thống chuỗi cung ứng, truy xuất nguồn gốc nông sản/thực phẩm. Dự án tập trung dữ liệu trên PostgreSQL, hỗ trợ phân quyền theo phạm vi và phối hợp giữa các bên cung cấp, phân phối, vận chuyển.

## Tính năng chính (Features)

- Đăng ký, đăng nhập bằng email/mật khẩu; JWT access token, refresh rotation, phát hiện sử dụng lại token và đăng xuất.
- Quản lý công ty, yêu cầu gia nhập, nhân viên và các gói chức năng kinh doanh.
- Quản lý workspace, đối tác tham gia, nhân viên được phân công và trần quyền của từng đối tác.
- RBAC ở ba phạm vi hệ thống, công ty, workspace; quyết định quyền dựa trên trạng thái hiện tại trong PostgreSQL.
- Audit log, idempotency cho các lệnh tạo quan trọng và phát sự kiện Kafka bằng Transactional Outbox.
- REST API có validation, phân trang, lỗi chuẩn; Swagger UI và healthcheck để tích hợp/vận hành.

## Công nghệ sử dụng (Tech Stack)

| Nhóm | Công nghệ |
|---|---|
| Ngôn ngữ và build | Java 21, Maven Wrapper |
| Backend | Spring Boot 4.0.10, Spring Web MVC, Validation, Spring Security |
| Dữ liệu | PostgreSQL 16, Spring Data JPA/Hibernate, Flyway |
| Cache và sự kiện | Redis 7, Apache Kafka 3.9 chạy KRaft |
| Xác thực | Nimbus JOSE/JWT, BCrypt |
| Lưu trữ object | MinIO cho local, Cloudflare R2 qua AWS S3 SDK v2 |
| Thư viện tích hợp | Lombok, Jackson 3, JTS, ZXing, Spring WebSocket/STOMP |
| Tài liệu và vận hành | springdoc-openapi 3.0.3, Swagger UI, Spring Boot Actuator, Docker Compose |

## Yêu cầu hệ thống (Prerequisites)

- JDK **21**; kiểm tra bằng `java -version`.
- Git để tải và quản lý mã nguồn.
- Docker Desktop đang chạy ở chế độ **Linux containers**, có Docker Compose v2.
- PowerShell trên Windows để dùng script `scripts/start-infra.ps1`; các lệnh bên dưới viết cho PowerShell.
- Kết nối mạng để tải Maven/dependency và build image MinIO lần đầu. Dockerfile dùng mã nguồn MinIO/mc chính thức đã ghim phiên bản.
- Các cổng mặc định `8080`, `5432`, `6379`, `9092`, `9000`, `9001` còn trống hoặc được đổi bằng biến môi trường.

Không cần cài Maven, PostgreSQL, Redis, Kafka hoặc MinIO riêng trên máy: Maven Wrapper và Docker Compose đã được cung cấp.

## Hướng dẫn cài đặt (Installation)

### 1. Tải mã nguồn

```powershell
git clone https://github.com/Loc0811/supply-trace-backend.git
cd supply-trace-backend
```

Nếu đã có checkout, mở terminal tại thư mục chứa `pom.xml`.

### 2. Tạo cấu hình local

```powershell
# Chỉ sao chép nếu chưa có .env, tránh ghi đè cấu hình đang dùng.
if (-not (Test-Path -LiteralPath .env)) {
    Copy-Item -LiteralPath .env.example -Destination .env
}
```

Điền credential local và `APP_JWT_SECRET` theo bảng bên dưới. `.env` được Git bỏ qua; không đưa credential thật vào README, source code hoặc commit.

### 3. Tải dependency và đóng gói

```powershell
./mvnw.cmd -B '-Dmaven.test.skip=true' package
```

Maven tự tải dependency từ `pom.xml` và tạo JAR trong `target/`. Lệnh này bỏ qua test, phù hợp quy trình kiểm chứng hiện tại của dự án.

## Cấu hình môi trường (Environment Variables)

Backend đọc file `.env` tại thư mục chạy; Docker Compose dùng cùng file để cấu hình các dịch vụ. Bắt đầu từ [.env.example](.env.example). Các giá trị trong cột mặc định bên dưới chỉ là cấu hình công khai, không phải credential thật.

### PostgreSQL và Redis

| Biến | Bắt buộc | Ý nghĩa / mặc định |
|---|---|---|
| `DB_NAME` | Có khi chạy Compose | Tên database; dùng nhất quán giữa Compose và backend. |
| `DB_USER` | Có khi chạy Compose | Tài khoản PostgreSQL do bạn cấu hình. |
| `DB_PASSWORD` | Có | Mật khẩu PostgreSQL do bạn tự đặt; không dùng placeholder. |
| `DB_HOST` | Không | Host PostgreSQL cho backend; mặc định `localhost`. |
| `DB_PORT` | Không | Cổng PostgreSQL trên máy host; mặc định `5432`. |
| `REDIS_HOST` | Không | Host Redis cho backend; mặc định `localhost`. |
| `REDIS_PORT` | Không | Cổng Redis; mặc định `6379`. |

### Kafka và Outbox

| Biến | Bắt buộc | Ý nghĩa / mặc định |
|---|---|---|
| `KAFKA_PORT` | Không | Cổng Kafka dành cho backend chạy ngoài Docker; mặc định `9092`. |
| `KAFKA_BOOTSTRAP_SERVERS` | Không | Ghi đè danh sách broker; mặc định `localhost:<KAFKA_PORT>`. |
| `APP_OUTBOX_ENABLED` | Không | Bật/tắt worker phát outbox; mặc định `true`. |
| `APP_OUTBOX_POLL_DELAY_MS` | Không | Khoảng nghỉ giữa các vòng poll, tính bằng mili giây; mặc định `1000`. |

### MinIO / Cloudflare R2

| Biến | Bắt buộc | Ý nghĩa / mặc định |
|---|---|---|
| `MINIO_API_PORT` | Không | Cổng S3 API local; mặc định `9000`. |
| `MINIO_CONSOLE_PORT` | Không | Cổng MinIO Console; mặc định `9001`. |
| `S3_ENDPOINT` | Có | Endpoint MinIO hoặc R2; local thường dùng `http://localhost:9000`. Đổi đồng bộ khi thay cổng API MinIO. |
| `S3_REGION` | Có | Region của S3-compatible service; MinIO local `us-east-1`, R2 `auto`. |
| `S3_BUCKET` | Có | Tên bucket; local init tạo bucket `supply-trace`, nên giữ cùng tên hoặc chuẩn bị bucket tương ứng. |
| `S3_ACCESS_KEY` | Có | Access key MinIO/R2; không điền giá trị thật vào tài liệu. |
| `S3_SECRET_KEY` | Có | Secret key MinIO/R2; không điền giá trị thật vào tài liệu. |
| `S3_PATH_STYLE` | Không | Kiểu địa chỉ S3; local `true`, cấu hình mẫu R2 dùng `false`. |

Bucket phải tồn tại và credential phải truy cập được bucket. Chuyển sang R2 cần dùng endpoint, credential và bucket của tài khoản R2; các dịch vụ local còn lại không thay đổi.

### Xác thực và bootstrap admin

| Biến | Bắt buộc | Ý nghĩa / mặc định |
|---|---|---|
| `APP_JWT_SECRET` | Có | Khóa HS256 ngẫu nhiên, ít nhất **32 byte UTF-8**; không có secret mặc định. |
| `APP_JWT_ACCESS_TTL` | Không | Thời hạn access token theo ISO-8601 Duration; mặc định `PT15M`. |
| `APP_JWT_REFRESH_TTL` | Không | Thời hạn refresh token; mặc định `PT168H`, phải lớn hơn access TTL. |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | Không | Email admin cần khởi tạo; để rỗng nếu không dùng bootstrap. |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | Không | Password bootstrap do bạn đặt, tối thiểu 12 ký tự và tối đa 72 byte UTF-8; chỉ cấu hình cùng email bootstrap. |

Bootstrap chỉ tạo user và gán quyền khi email chưa tồn tại; không đổi mật khẩu/nâng quyền user đã có. Sau khi khởi tạo xong, có thể bỏ cấu hình password bootstrap khỏi môi trường chạy thông thường.

### Server và tích hợp bổ sung

| Biến | Bắt buộc | Ý nghĩa / mặc định |
|---|---|---|
| `SERVER_ADDRESS` | Không | Địa chỉ bind backend; mặc định `127.0.0.1`. Dùng `0.0.0.0` khi chủ động mở demo LAN. |
| `SERVER_PORT` | Không | Cổng HTTP backend; mặc định `8080`. |
| `ANTHROPIC_API_KEY` | Không | Biến dự phòng cho tích hợp trích xuất tài liệu AI; để rỗng khi không sử dụng. |

Các biến host/server có thể bổ sung vào `.env` dù không liệt kê sẵn trong template.

## Cách sử dụng (Usage)

### 1. Chạy hạ tầng local

Bật Docker Desktop trước, sau đó:

```powershell
./scripts/start-infra.ps1
```

Script chạy PostgreSQL, Redis, Kafka, MinIO; chờ healthcheck và khởi tạo topic/bucket. Nếu Docker CLI chưa có trong PATH, script có hỗ trợ tìm bản Docker Desktop theo người dùng hoặc nhận đường dẫn:

```powershell
./scripts/start-infra.ps1 -DockerCommand '<duong-dan-tuyet-doi-den-docker.exe>'
```

### 2. Chạy backend

```powershell
./mvnw.cmd spring-boot:run
```

Hoặc chạy JAR đã đóng gói:

```powershell
java -jar target/supply-trace-backend-0.0.1-SNAPSHOT.jar
```

Chỉ chọn một cách chạy tại một thời điểm. Nếu cổng 8080 đang được sử dụng, kiểm tra đúng tiến trình trước khi dừng hoặc đổi `SERVER_PORT`.

### 3. Mở API và kiểm tra dịch vụ

| Dịch vụ | Địa chỉ local mặc định |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui/index.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Healthcheck | http://localhost:8080/actuator/health |
| MinIO Console | http://localhost:9001 |
| MinIO S3 API | http://localhost:9000 |

```powershell
Invoke-RestMethod -Uri http://localhost:8080/actuator/health
```

Trên Swagger UI, gọi `/api/v1/auth/register`, sau đó `/api/v1/auth/login`. Dùng **accessToken** với nút **Authorize** để gọi các API cần xác thực; refresh token chỉ dùng tại `/api/v1/auth/refresh`.

Ví dụ gọi API với access token đang giữ trong bộ nhớ:

```powershell
$loginBody = @{
    email = '<email-da-dang-ky>'
    password = '<mat-khau-cua-ban>'
} | ConvertTo-Json

$session = Invoke-RestMethod -Uri http://localhost:8080/api/v1/auth/login `
    -Method Post -ContentType 'application/json' -Body $loginBody

$headers = @{ Authorization = 'Bearer ' + $session.accessToken }
Invoke-RestMethod -Uri http://localhost:8080/api/v1/auth/me -Headers $headers
```

Trong ví dụ, `$session` là kết quả JSON từ API login; không in token ra log hay commit vào repository.

### 4. Dừng ứng dụng

- Nhấn `Ctrl+C` tại terminal backend.
- Nếu Docker CLI có trong PATH, dừng hạ tầng và giữ volume bằng:

```powershell
docker compose down
```

Kế hoạch triển khai, task, branch, commit và bằng chứng từng giai đoạn nằm trong [Sprint 0](docs/sprint0.md) và [Sprint 1](docs/sprint1.md).
