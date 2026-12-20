# 04. 1Q 도메인 테이블 & REST API 명세서 (`1Q-L1`)

> **연계 4DX 선행지표**: **`1Q-L1`** (매주 1Q 설계·보안 산출물 2개 영역 문서화)  
> **범위**: 1Q 구축·검증·이관 대상 6대 핵심 도메인(인증/RBAC/로그, 제품/포장사양, 제조사/브랜드/채널/BOM, 클레임, 공지, 파일/대시보드)의 실제 PostgreSQL 17 테이블 정의와 REST API 계약.

---

## 1. 1Q 도메인 텍스트 ERD (주요 연관관계)

```text
  [roles] (id, role_key UK, allowed_menus JSON, allowed_permissions JSON)
     ▲ (role 문자열 매핑)
  [users] (id, username UK, password BCrypt, manufacturer_id FK, enabled, locked) ──▶ [manufacturers] (id, name UK, identification_code, is_deleted)
                                                                                            ▲
  [brands] (id, name UK, type) ◀──(brand_id FK)── [products] (id, item_code UK, version @Version, is_deleted) ◀──(product_id FK)── [packaging_specifications] (id, inbox/outbox/pallet, bomItems)
                                                        │                                                                                    │
                                                        └────▶ [product_sales_channels] ◀──── [sales_channels] (id, name UK, is_deleted)     └──▶ [packaging_spec_bom_items] / [revisions]

  [claims] (id, claim_number UK, receipt_date, item_code, manufacturer, shared_with_manufacturer, is_deleted)
  [announcements] (id, announcement_number UK, category_id FK, target_type, is_deleted) ──▶ [announcement_categories]
  [access_logs] (id, username, action, page_url, ip_address, created_at)
  [audit_logs] (id, entity_type, entity_id, action, modifier, record_hash SHA-256)
  [stored_files] (file_path PK, file_name, content_type, file_size, file_data BYTEA)
```

---

## 2. 1Q 주요 DB 테이블 정의표 (실제 JPA 엔티티 기준)

| 테이블명 (`엔티티`) | PK / Unique | 주요 컬럼 및 타입·제약 | 인덱스 · 소프트삭제 · 동시성 | 출처 |
|---|---|---|---|---|
| **`users`** (`User`) | `id` (`IDENTITY`) / `username` (`UK`) | `username` NOT NULL, `password` NOT NULL(BCrypt), `name`, `company_name`, `manufacturer_id`(FK→`manufacturers`), `department`, `email`, `phone`, `role`, `enabled` NOT NULL, `failed_attempts`, `locked`, `password_reset_required`, `email_verified`, `verification_token` | `idx_verification_token` | `User.java:18-81` |
| **`roles`** (`Role`) | `id` (`IDENTITY`) / `role_key` (`UK`) | `role_key` NOT NULL, `display_name` NOT NULL, `description`(TEXT), `is_system_role`, `allowed_menus`(TEXT JSON), `allowed_permissions`(TEXT JSON), `dashboard_layout_id`, `created_at`, `updated_at` | `@Cacheable("roles")`, 시스템 역할 보호 | `Role.java:21-64` |
| **`access_logs`** (`AccessLog`) | `id` (`IDENTITY`) | `username` NOT NULL, `name`, `action` NOT NULL(`LOGIN`/`LOGOUT`/`PAGE_MOVE`), `page_url`, `page_name`, `ip_address`, `user_agent`, `created_at` | 불변 트래픽 로그 (`90일` 후 스케줄러 정리) | `AccessLog.java:19-46` |
| **`audit_logs`** (`AuditLog`) | `id` (`IDENTITY`) | `entity_type`, `entity_id`, `action`(`CREATE`/`UPDATE`/`DELETE`/`RESTORE`), `modifier`, `modified_at`, `description`(TEXT), `old_value`(TEXT), `new_value`(TEXT), `record_hash` (`VARCHAR(64)` SHA-256) | 영구 불변 보존 (물리 삭제 금지) | `AuditLog.java:19-100` |
| **`products`** (`Product`) | `id` (`IDENTITY`) / `item_code` (`UK`) | `item_code` NOT NULL(`<=50`), `product_name` NOT NULL(`<=255`), `english_product_name`, `product_type`, `product_family`(`COSMETICS` 등), `brand_id`(FK), `manufacturer_id`(FK), `version` (`@Version`), `is_deleted` | `idx_item_code`, `idx_products_active_created`, `idx_products_dimensions_status`, `idx_product_name` / `@SQLRestriction` / `@Version` 낙관적 락 | `Product.java:15-89` |
| **`packaging_specifications`** (`PackagingSpecification`) | `id` (`IDENTITY`) | `product_id` NOT NULL(FK→`products`), `barcode`, `lab_number`, `management_type`, `approval_chain_json`(TEXT), `marking_method`, `inbox_*`/`outbox_*`/`pallet_*` 스펙, `bomItems`(`1:N`) | `ProductDrawer` 3시트 사양 & 개정/BOM 스냅샷 | `PackagingSpecification.java:17-90` |
| **`brands`** (`Brand`) | `id` (`IDENTITY`) / `name` (`UK`) | `name` NOT NULL, `type` NOT NULL(기본 `기타`), `productCount`(`@Formula` 활성 제품 집계), `created_at`, `updated_at` | Redis/Caffeine `"brands"` 캐시 연동 | `Brand.java:14-46` |
| **`manufacturers`** (`Manufacturer`) | `id` (`IDENTITY`) / `name` (`UK`) | `name` NOT NULL, `category`, `identification_code`, `manufacturer_code`, `contact_person`, `department`, `position`, `phone_number`, `email`, `active`, `is_deleted`, `deleted_at` | `@SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")` | `Manufacturer.java:14-75` |
| **`sales_channels`** (`SalesChannel`) | `id` (`IDENTITY`) / `name` (`UK`) | `name` NOT NULL, `channel_code`, `pallet_type`, `pallet_spec`, `channel_sticker_required`, `max_stack_height_mm`, `pad_and_frame_required`, `exp_date_format`, `pop_required`, `cushioning_standard`, `special_notes`(TEXT), `unit_box_marking_rule`(TEXT), `is_deleted` | `@SQLDelete` + `@SQLRestriction` 소프트 삭제 | `SalesChannel.java:21-80` |
| **`claims`** (`Claim`) | `id` (`IDENTITY`) / `claim_number` (`UK`) | `receipt_date` NOT NULL, `country` NOT NULL, `item_code` NOT NULL, `product_name` NOT NULL, `lot_number`, `is_lot_unknown`, `complaint_category`, `product_type`, `safety_eval_required`, `safety_evaluation_id`, `manufacturer` NOT NULL, `shared_with_manufacturer`, `is_deleted`, `deleted_at` | `idx_claim_number`, `idx_claims_receipt_mfr`, `idx_claim_receipt_date`, `idx_claim_item_code`, `idx_claim_product_name`, `idx_claim_manufacturer`, `idx_claim_shared_with_manufacturer` / `@SQLRestriction` | `Claim.java:18-90` |
| **`announcements`** (`Announcement`) | `id` (`IDENTITY`) / `announcement_number` (`UK`) | `announcement_number` NOT NULL(`ANC-YYYYMMDD-000`), `title` NOT NULL, `content`(TEXT), `target_roles`(TEXT), `category_id`(FK), `target_type`(`ALL`/`CATEGORY`/`MANUFACTURER`), `email_sent`, `email_sent_at`, `created_by_username`, `is_deleted` | `@SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")` | `Announcement.java:20-80` |
| **`stored_files`** (`StoredFile`) | `file_path` (`PK`, `VARCHAR(500)`) | `file_name` NOT NULL, `content_type`(`VARCHAR(100)`), `file_size`(`BIGINT`), `file_data`(`BYTEA` NOT NULL), `created_at`, `updated_at` | 컨테이너 재기동 자가복구 원천 저장소 | `StoredFile.java:20-51` |

---

## 3. 1Q 전체 REST API 명세표

| 도메인 | Method | URL | 접근 권한 (`@PreAuthorize` / 보안정책) | 요청 파라미터 / DTO | 응답 구조 | 조회·페이징·보안 규칙 | 소스 파일:라인 |
|---|---|---|---|---|---|---|---|
| **인증·가입** | `POST` | `/api/auth/login` | 공개 (`RateLimitFilter` 20/m) | Form `username`, `password` | `200 JSON` + `QMS_SESSION_V2` | 5회 실패 잠금(admin 제외), IP 15분 429 방어 | `SecurityConfig.java:160-165` |
| **인증·가입** | `GET` | `/api/auth/me` | 인증 사용자 (`401` 미로그인) | - | `ApiResponse<Map>` (`roles`, `allowedMenus`) | 세션 사용자 프로필·동적 권한·`manufacturerId` | `AuthController.java:200-234` |
| **인증·가입** | `POST` | `/api/auth/verify-company` | 공개 (`RateLimitFilter` 10/m) | `VerifyCompanyRequestDto` (`type`, `companyCode`/`inviteToken`) | `ApiResponse` (`companyName`, `departments`) | 회사 식별코드 검증 후 단일 회사+부서만 반환 | `AuthController.java:66-69`, `AuthService.java:115-139` |
| **인증·가입** | `POST` | `/api/auth/register` | 공개 (이메일 인증 후 승인대기) | `RegisterRequestDto` (`@Valid`) | `ApiResponse<String>` | BCrypt 해싱, 복잡도 8~64자 검증, 초기 비활성 | `AuthController.java:75-80`, `AuthService.java:146-210` |
| **인증·가입** | `POST` | `/api/auth/password-reset/*` | 공개 (`check-user`, `send-code`, `verify-code`, `confirm`) | `PasswordResetDto.*` (`@Valid`) | `ApiResponse` | 6자리 본인인증 코드 + 1회용 `resetToken` | `AuthController.java:134-175` |
| **사용자관리** | `GET` | `/api/admin/users` | `@perm.can('users', 'VIEW')` | `name`, `companyName`, `department`, `role` | `List<UserResponseDto>` | 패스워드 해시 노출 차단을 위해 DTO 변환 | `AdminController.java:55-77` |
| **사용자관리** | `POST` | `/api/admin/users/{id}/approve` | `@perm.can('users', 'EDIT')` | Path `id` | 승인 완료 응답 | 대시보드 캐시 무효화(`@CacheEvict`) | `AdminController.java:86-90` |
| **권한관리** | `GET/POST/PUT/DELETE` | `/api/admin/roles` (`/{id}`) | `@perm.can('roles', 'VIEW'/'EDIT')` | `Role` (`@Valid`) | `List<Role>` / `Role` | `allowedMenus`·`allowedPermissions` 저장 및 권한 캐시 즉시 무효화 | `RoleManagementController.java:37-81` |
| **접근·감사로그** | `GET` | `/api/logs/access` | `@perm.can('accessLogs', 'VIEW')` | `keyword`, `startDate`, `endDate`, `page`, `size` | `Page<AccessLog>` / `List` | `PageableUtils.clamp` 상한 보호, `createdAt DESC` | `AccessLogController.java:40-53` |
| **접근·감사로그** | `POST` | `/api/logs/access/page-move` | 인증/익명 허용 (`RateLimitFilter` 60/m) | `{ pageKey, pageTitle }` | `200 OK` | MDI 탭 이동 체류 로그 수집 | `AccessLogController.java:62-74` |
| **접근·감사로그** | `GET/POST` | `/api/admin/logs` (`/{logId}/restore`) | `@perm.can('logs', 'VIEW'/'EDIT')` | `entityType`, `search`, `startDate`, `endDate`, `pageable` | `Page<AuditLog>` | 불변 감사로그 조회(물리삭제 API 없음) 및 스냅샷 복원 | `AdminLogController.java:34-51` |
| **대시보드** | `GET` | `/api/dashboard` · `/stats` | `isAuthenticated()` | - | 집계 KPI·차트 맵 | `ROLE_MANUFACTURER` 자사 데이터 한정 필터 | `DashboardController.java:43-70` |
| **제품마스터** | `GET` | `/api/products` (`/{id}`) | `isAuthenticated()` | `page=0`, `size=50` | `Page<ProductSummaryRecord>` / `Product` | `ROLE_MANUFACTURER` 자사 제품 격리(타사 403) | `ProductController.java:55-98` |
| **제품마스터** | `POST/PUT` | `/api/products` (`/{id}`) | `ADMIN`/`QUALITY`/`RESPONSIBLE_SALES` or `MENU_PRODUCTS_EDIT` | `Product` (`@Valid`) | `Product` | `@Version` 낙관적 락, 중복 체크(`/check-duplicate/{itemCode}`) | `ProductController.java:107-140` |
| **포장사양서** | `GET` | `/api/packaging-specs/product/{productId}` | 인증 + `canAccessProduct` IDOR 검증 | Path `productId` | `List<PackagingSpecification>` | `ROLE_MANUFACTURER` 타사 품목 사양서 `403` 차단 | `PackagingSpecificationController.java:122-130` |
| **제조사마스터** | `GET` | `/api/manufacturers` (`/departments`) | `isAuthenticated()` (비로그인 `401`) | `companyName` (부서조회) | `List<Manufacturer>` / `Map` | `ROLE_MANUFACTURER` 본인 회사 1건만 반환 (`403` 타사 차단) | `ManufacturerController.java:42-77` |
| **제조사마스터** | `POST/PUT/DELETE` | `/api/manufacturers` (`/{id}`) | `ADMIN`/`QUALITY`/`RESPONSIBLE_SALES` (`DELETE`: `ADMIN`) | `Manufacturer` (`@Valid`) | `Manufacturer` | `setId(null)` Mass Assignment 방어 | `ManufacturerController.java:86-120` |
| **브랜드·채널·BOM** | `GET/POST/PUT/DELETE` | `/api/brands`, `/api/admin/master-data/sales-channels`, `/api/admin/bom-categories`, `/api/admin/master-data/*` | 조회 인증, 등록/수정은 `ADMIN`/`QUALITY_TEAM`/동적 권한 | 엔티티별 `@Valid` JSON | 엔티티 리스트 / 단건 | `@Cacheable("brands")`, `SalesChannel` 소프트 삭제, `ROLE_RESPONSIBLE_SALES` 동적 제어 | `BrandController.java`, `SalesChannelController.java`, `BomCategoryController.java`, `MasterDataController.java` |
| **클레임** | `GET` | `/api/claims` · `/api/claims/paged` · `/{id}` | `isAuthenticated()` | `startDate`, `endDate`, `itemCode`, `manufacturer`, `sharedWithManufacturer`, `isCriticalClaim`, `page`, `size` | `Page<Claim>` / `Claim` | `ROLE_MANUFACTURER`는 `sharedWithManufacturer=true` & 자사 건만 허용, 기본 3개월 | `ClaimController.java:65-144` |
| **클레임** | `POST` | `/api/claims/{id}/upload-response` | `ADMIN`/`QUALITY`/`QUALITY_TEAM`/`RESPONSIBLE_SALES`/`MANUFACTURER` | Multipart `file` (`<=10MB`) | `/uploads/...` URL 문자열 | 제조사 대책 회신 파일 저장 + Tika MIME 검증 | `ClaimController.java:314-335` |
| **전체공지** | `GET/POST/PUT/DELETE` | `/api/announcements` (`/active`) | `@perm.can('announcements', ...)` (`/active`는 전체) | `Announcement` (`@Valid`) | `List<Announcement>` | 타사/타부서 노출 차단, 메일 발송 & 수신자 검색 | `AnnouncementController.java:43-90` |
| **파일서빙** | `GET` | `/uploads/**` | 컨트롤러 내 인증 필수 (`401`/`403`) | URI 경로 | 파일 스트림 (`Resource`) | Path Traversal 403, `stored_files`/S3 자가복구, `ETag 304`, `nosniff` | `FileServingController.java:67-186` |
