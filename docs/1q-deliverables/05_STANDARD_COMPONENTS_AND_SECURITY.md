# 05. 표준 컴포넌트 · 커스텀 훅 & 보안 · 권한 정의서 (`1Q-L1`)

> **연계 4DX 선행지표**: **`1Q-L1`** (매주 1Q 설계·보안 산출물 2개 영역 문서화)  
> **목적**: 프론트엔드 공용 UI 컴포넌트·훅 재사용 규격과 백엔드·프론트엔드 전 계층의 RBAC·IDOR·프록시·속도제한 보안 통제 기준을 정의합니다.

---

## 1. 프론트엔드 표준 공용 컴포넌트 카탈로그 (`frontend/src/components/common/`)

> **스타일 공통 제약**: 모든 공용 컴포넌트는 Tailwind CSS를 사용하지 않으며, `index.css`, `ag-theme-alpine`, MUI `sx`, 또는 인라인 `style`만 사용합니다.

| 컴포넌트명 | 파일 경로 | 주요 역할 및 핵심 동작 | 주요 Props 계약 |
|---|---|---|---|
| **`DataGrid`** | `components/common/DataGrid.jsx:28-60` | `rowHeight={54}` 표준 AG-Grid 래퍼; `useGridTabRecovery`·`useGridStatePersistence`·`useResponsiveGridColumns` 자동 연동, `popupParent={document.body}`, 상단 건수·하단 페이징 바 | `rowData`, `columnDefs`, `onRowDoubleClicked`, `paginationPageSize=50`, `storageKey`/`gridKey`, `isActive=true`, `loading`, `loadingMessage` |
| **`CommonLoadingView`** | `components/common/CommonLoadingView.jsx:17-60` | 통합 로딩 뷰; `variant="page"`는 `position: absolute; inset: 0` + 상단 `LinearProgress` + 중앙 카드 스피너(비활성 탭 간섭 차단), `variant="inline"`은 컴팩트 스피너 | `variant='inline'|'page'`, `message`, `subMessage`, `minHeight='140px'` |
| **`ManufacturerRecipientAutocomplete`** | `components/common/ManufacturerRecipientAutocomplete.jsx:62-120` | 선택 제조사(`manufacturerName`) + 선택적 사내 담당자(`allowInternal`)만 자동완성 후보로 노출(타사 연락처 노출 차단); 타 제조사 이메일 직접 입력 시 빨간 `Chip` 경고 및 `onCrossVendorChange` 콜백 발생 | `manufacturerName`, `value`, `onChange`, `recipients`, `allowInternal=true`, `onCrossVendorChange`, `disabled`, `size='small'` |
| **`StandardWorkspaceDrawer`** | `components/common/StandardWorkspaceDrawer.jsx:38-60` | `createPortal(..., document.body)` 우측 워크스페이스 드로어; LNB 보존 오버레이, `useNavigationGuard` 연동(`isDirty`/`autoDirty` 시 미저장 이탈 경고), 규제 배지 푸터 | `isOpen`, `onClose`, `title`, `subtitle`, `docNumber`, `revision`, `statusBadge`, `tabs`, `activeTab`, `onTabChange`, `isDirty`, `onSave`, `onDiscard` |
| **`CommonFilePreviewModal`** | `components/common/CommonFilePreviewModal.jsx:16-60` | 전체 화면 고화질 이미지(`<img>`)·PDF(`<iframe>`) 미리보기 모달(`zIndex: 99999`), 원본 다운로드 지원, `Escape` 키 및 배경 클릭 닫기 | `isOpen=true`, `file` (URL 문자열 또는 `{ url, title, name, type }`), `title`, `onClose` |
| **`GlobalErrorBoundary` & `TabErrorBoundary`** | `components/common/GlobalErrorBoundary.jsx:18-60` | React 렌더링 크래시 격리 및 화면 백화 방지; 오류 포착 시 `reportGlobalError`로 서버 자동 전송 및 탭 전환 시 오류 상태 자동 리셋 | `children`, (`TabErrorBoundary`는 활성 `tabKey` 기준 오류 경계 분리) |

---

## 2. 표준 커스텀 훅 카탈로그 (`frontend/src/hooks/` & `usePermissions.js`)

| 훅 이름 | 파일 경로 | 핵심 목적 및 반환 계약 | 사용 시 필수 규칙 |
|---|---|---|---|
| **`useDataLoading`** | `hooks/useDataLoading.js:41-70` | API 응답 후 `finishLoadingAfterPaint` (`requestAnimationFrame` 2중 호출)로 DOM 페인트 완료 시점까지 로딩 오버레이 유지 + `mountedRef` 언마운트 안전 가드 | 반환: `{ loading, setLoading, startLoading, finishLoading }` — 대용량 그리드 조회 시 `finally`에서 `finishLoading()` 사용 |
| **`useGridTabRecovery`** | `hooks/useGridTabRecovery.js` | 비활성 MDI 탭에서 복귀(`isActive` 전환)할 때 AG-Grid `hideOverlay()` + `refreshCells({ force: true })` 실행 | `DataGrid.jsx:52` 내장; 별도 페이지 래퍼 사용 시 `isActive` prop 필수 전달 |
| **`useDateRangePreset`** | `hooks/useDateRangePreset.jsx:11-70` | 로컬 타임존 기준 `YYYY-MM-DD` 변환(`formatLocalDate`), 3개월(`DEFAULT_RANGE_MONTHS=3`)/1년(`AUDIT_RANGE_YEARS=1`) 기본 기간 및 전체/월/분기/반년/년 프리셋 버튼 제공 | 반환: `{ applyPreset, renderPresetButtons }` |
| **`usePermissions`** | `usePermissions.js:16-70` | `user.roles` 내 `allowedMenus` JSON(레거시 CSV 하위 호환) 및 `allowedPermissions` 배열 파싱 | 반환: `{ isAdmin, canView, canEdit, canDelete, hasPerm, getAccessProps, ... }` — `ROLE_ADMIN`은 무조건 허용 |

---

## 3. 역할(Role)별 메뉴 · 액션 · 데이터 노출 매트릭스

> **동적 제어 원칙**: 백엔드 `RoleManagementController`(`/api/admin/roles`)에서 역할별 `allowedMenus`(메뉴별 `VIEW`/`EDIT`/`DELETE`)와 `allowedPermissions`(세부 기능 키)를 수정하면 `CustomUserDetailsService`와 프론트엔드 `usePermissions`가 즉시 동기화됩니다. 아래 매트릭스는 1Q 핵심 메뉴 기준 기본 권한 구조입니다.

| 역할 / 메뉴 그룹 | `ROLE_ADMIN` (관리자) | `ROLE_QUALITY` / `QUALITY_TEAM` (품질팀) | `ROLE_RESPONSIBLE_SALES` (책임영업) | `ROLE_USER` (일반 사내) | `ROLE_MANUFACTURER` (협력 제조사) |
|---|---|---|---|---|---|
| **사용자승인·권한·로그·Swagger** (`users`, `roles`, `accessLogs`, `logs`, `apiDocs`) | 전체 (`VIEW`/`EDIT`/`DELETE`) + Swagger UI | 차단 (단, `roles` 동적 허용 시 일부 조회) | 차단 | 차단 | **전면 차단 (403)** |
| **시스템 대시보드** (`dashboard`) | 전체 사내 집계 | 전체 사내 집계 | 전체 사내 집계 | 허용 범위 조회 | **자사 연관 데이터만 집계** (`DashboardController.java:22`) |
| **제품코드 마스터 & 포장사양서** (`products`) | 전체 CRUD + 엑셀 | 전체 CRUD + 엑셀 | 동적 권한(`MENU_PRODUCTS_EDIT`) 기준 제어 | 읽기(`VIEW`) 전용 (쓰기 403 차단) | **본인 배정 품목·포장사양서만 조회 (타사 IDOR 403 차단)** |
| **제조사 마스터** (`manufacturers`) | 전체 CRUD + 삭제 | 등록·수정·조회 | 동적 권한 기준 등록·수정·조회 | 조회 제한적 허용 | **본인 소속 회사 1건만 조회** (`ManufacturerService.java:25, 31`) |
| **유통채널 · 브랜드 · BOM** (`salesChannels`, `brands`, `bomCategories`, `bomMaster`) | 전체 CRUD | 전체 CRUD/조회 | 동적 권한 기준 제어 | 읽기(`VIEW`) 전용 | 필요 품목 연계 정보 외 관리 메뉴 차단 |
| **클레임 조회 및 입력** (`claims`) | 전체 CRUD + 공유 + 삭제 | 전체 조회·조사·메일 발송 | 조회 및 1차 접수/등록 | 읽기 전용 | **자사 공유 건(`sharedWithManufacturer=true`)만 조회 + 대책 입력/회신 업로드만 허용** |
| **전체공지** (`announcements`) | 전체 CRUD + 메일 발송 | 권한 부여 시 조회/발송 | 조회 | 활성 공지(`GET /api/announcements/active`) 조회 | **자사 대상 활성 공지만 조회** |
| **보안 파일 서빙** (`/uploads/**`) | 전체 열람/다운로드 | 전체 열람/다운로드 | 업무 범위 열람 | 업무 범위 열람 | **본인 소속·공유 파일만 허용 (`/dms/`, `/internal/`, `/users/`, `/bug-reports/`, 타사명 경로 403 차단)** |

---

## 4. 외부 접속 및 웹 보안 6중 방어 통제 명세

| 방어 계층 | 통제 대상 | 구체적 구현 및 차단 응답 | 증빙 (`파일명:라인`) |
|---|---|---|---|
| **1. First-Party 쿠키 프록시** | `QMS_SESSION_V2`, `XSRF-TOKEN` | 리버스 프록시(`cfProxy.js`)가 백엔드 `Set-Cookie`의 외부 `Domain=` 제거 후 `SameSite=Lax; Secure; HttpOnly; Path=/`로 재작성 (`XSRF-TOKEN`은 JS 읽기 허용을 위해 `HttpOnly` 제외) | `frontend/lib/cfProxy.js:37-91, 142-149` |
| **2. Origin / Referer CSRF 가드** | 상태 변경 요청 (`POST/PUT/DELETE/PATCH`) | `PreflightBypassFilter`(`HIGHEST_PRECEDENCE`) 및 `SecurityConfig` `OncePerRequestFilter`에서 허용된 도메인(`ALLOWED_ORIGINS` + `cors.allowed-origins`) 외 요청 시 **403 Forbidden** JSON 반환 | `PreflightBypassFilter.java:39-46, 160-186`, `SecurityConfig.java:77-111` |
| **3. 회원가입 제조사 목록 은닉** | 비로그인 회원가입 | `GET /api/manufacturers` 비로그인 **401 차단**; `POST /api/auth/verify-company`로 회사 식별코드/초대토큰 검증 통과 시에만 단일 회사명과 부서 목록 반환 + 분당 10회 속도 제한 | `ManufacturerController.java:42-49`, `AuthController.java:65-69`, `AuthService.java:87-139`, `RateLimitFilter.java:149-152` |
| **4. 수평적 IDOR 차단** | 제조사 계정(`ROLE_MANUFACTURER`) | 포장사양서(`canAccessProduct`), 제품·클레임·제조사·대시보드·수신자 검색(`search-recipients`)·파일서빙(`canManufacturerAccessFile`) 전 구간 서버 측 소속 제조사 강제 검증 | `PackagingSpecificationController.java:49-84`, `ClaimController.java:28-33`, `FileServingController.java:108-115, 220-250` |
| **5. 오발송·XSS·업로드 검증** | 메일 수신자 · 리치텍스트 · 파일 | `ManufacturerRecipientAutocomplete` 타 제조사 이메일 감지 경고; `XssSanitizer` Jsoup HTML 정제; `FileStorageService` Tika MIME 매직넘버 + 10MB 한도 + SVG/XML 격리 + Path Traversal 403 차단 | `ManufacturerRecipientAutocomplete.jsx:106-120`, `XssSanitizer.java:32-52`, `FileStorageService.java:35-48, 79-90` |
| **6. RateLimit & 무차별대입 방어** | 로그인 · 인증 · 업로드 · 메일 | Bucket4j (`vendor-upload` 10/m, `verify-company` 10/m, `login` 20/m, `upload` 10/m, `email` 10/m) → `429 Too Many Requests`; 로그인 5회 실패 계정 잠금 + IP 15분 차단 | `RateLimitFilter.java:84-183`, `CustomAuthenticationFailureHandler.java:49-109` |
