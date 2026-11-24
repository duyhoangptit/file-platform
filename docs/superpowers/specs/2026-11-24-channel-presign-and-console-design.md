# File platform — presign theo kênh, quét virus bật/tắt, Platform Console

Ngày: 2026-11-24 · Trạng thái: chờ duyệt

## Mục đích

file-platform là dịch vụ nền: **chỉ cấp presigned URL upload/download theo yêu cầu của các kênh** (service
nghiệp vụ như ticket-service). Nhân viên/khách không gọi trực tiếp; mọi upload/download gắn với một nghiệp vụ, và
quyền xem file do **service nghiệp vụ** quyết định (nó biết ai được xem yêu cầu hoàn vé R-123, file-platform thì
không). Vận hành quản lý qua module **File** trong Platform Console (SSO identity, quyền `file.*`).

## Mục tiêu / không làm / không được xảy ra

- Mục tiêu: API kênh (service-to-service) để initiate/confirm upload (thường + multipart) và lấy URL tải, file gắn
  `channel` + tham chiếu nghiệp vụ; quét virus bật/tắt (toàn hệ thống + theo category); API quản trị + màn hình
  console; component `@vsp/files` để app nghiệp vụ nhúng.
- Không làm (lần này): đổi luồng job export/import (giữ nguyên, xem "Còn mở"); UI upload/download độc lập cho
  người dùng cuối.
- Không được xảy ra: tải được file chưa `CLEAN`; một kênh đọc/ghi file của kênh khác hoặc category không được cấp;
  header `X-User-Id` giả mạo được (bỏ hẳn cơ chế tin header).

## Luồng

```text
Upload:   App nghiệp vụ (@vsp/files) → API nghiệp vụ → service nghiệp vụ kiểm quyền nghiệp vụ
          → POST file-platform /api/channel/v1/uploads {categoryCode, filename, mime, size, referenceType, referenceId,
            actorId}  (X-Channel-Key)  → presigned PUT (hoặc multipart part URLs)
          → trình duyệt PUT lên RustFS/MinIO → service nghiệp vụ → POST .../uploads/{id}/confirm
          → (quét nếu bật) → CLEAN
Download: App → API nghiệp vụ → kiểm quyền nghiệp vụ → GET file-platform /api/channel/v1/files/{id}/download-url
          → presigned GET (chỉ khi CLEAN, file thuộc kênh gọi)
```

## Thiết kế

### Kênh (thay shared secret chung)

Bảng `channel_clients`: `channel_code` (vd `TICKET`), `api_key_hash` (SHA-256, key chỉ hiện một lần lúc tạo/xoay),
`allowed_category_codes`, `is_active`, audit cột. Header `X-Channel-Key`. Mỗi request kiểm: kênh active, category
được cấp, file thuộc đúng kênh. Quản lý kênh (tạo, xoay key, tắt, cấp category) trên console. `/api/internal/**`
hiện có (shared secret) chuyển sang cùng cơ chế kênh rồi bỏ.

### File gắn nghiệp vụ

`file_assets` thêm `channel_code`, `reference_type`, `reference_id` (có index), `actor_id` (người thao tác do kênh
khai, chỉ để audit). Kiểm quyền chủ sở hữu theo `X-User-Id` bỏ: quyền nghiệp vụ ở kênh, quyền dữ liệu ở file-platform
là "đúng kênh".

### Quét virus

- Toàn hệ thống: `app.virus-scan.enabled` + `app.virus-scan.clamd.host/port` (ClamAV `clamd`, giao thức INSTREAM).
  Health indicator báo engine sống/chết.
- Theo category: `file_categories.require_virus_scan` (đã có cột) — bật/tắt trên console, chỉ bật được khi toàn
  hệ thống bật; áp dụng cho file upload sau thời điểm đổi.
- Khi bật: confirm chuyển `UPLOADED_DMZ → SCANNING`, `VirusScanProcessor` (theo `AbstractJobProcessor`) quét rồi CAS
  `SCANNING → CLEAN` hoặc `→ INFECTED → QUARANTINED` (`scan_status` tương ứng, audit). Khi tắt (hoặc category không
  yêu cầu): giữ luồng hiện tại `UPLOADED_DMZ → CLEAN`, `scan_status = SKIPPED`.

### Bảo mật API

| Đường dẫn | Ai gọi | Xác thực |
|---|---|---|
| `/api/channel/v1/**` | service nghiệp vụ | `X-Channel-Key` (kênh) |
| `/api/admin/v1/**` | Platform Console | JWT identity (JWKS realm nhân viên), quyền `file.*` |
| actuator health/prometheus, OpenAPI | hạ tầng | mở |

Quyền (identity application `file`, migration seed mới): `file.category.manage`, `file.asset.view`,
`file.asset.download`, `file.asset.quarantine` (xoá/thả file cách ly), `file.channel.manage`,
`file.template.manage`, `file.job.view`, `file.audit.view`. Vai trò: `FILE_ADMIN` (nhạy cảm, đủ quyền),
`FILE_OPERATOR` (view, download, job, audit), `FILE_AUDITOR` (view, audit).

### API quản trị (console)

Category CRUD (MIME, dung lượng, retention, public, quét); tra cứu file (lọc kênh, nghiệp vụ, category, trạng thái
lưu trữ/quét, khoảng thời gian; **keyset pagination**); URL tải cho vận hành (audit); xử lý file cách ly; kênh
(tạo/xoay key/tắt/cấp category); template (danh sách, phiên bản, upload phiên bản mới); job (danh sách, chi tiết, lỗi);
audit log. Trạng thái engine quét.

### Frontend

- Module **File** trong Platform Console (cùng cách catalog/notification): Category · Tra cứu file · Kênh · Template ·
  Job · Audit · trạng thái quét virus.
- `@vsp/files` (SDK tầng 0): `<FileUpload>` (thường + multipart, tiến độ, huỷ) và `<FileLink>`; nhận hàm gọi **API
  nghiệp vụ** (không gọi thẳng file-platform), nên mỗi app sản phẩm tự nối vào service của mình.

### Local / triển khai

compose.local: thêm `file` (DB `file`, bucket RustFS), `clamav` (tuỳ chọn, bật bằng biến). Console route
`/svc/file`.

## Còn mở (không chặn)

- Job export/import (`/exports`, `/imports`) đang theo user: sau này chuyển sang kênh cùng cơ chế.
- Retention: job dọn file quá `retention_days` (chưa có).
- mTLS thay `X-Channel-Key` khi có PKI nội bộ (giống identity).
