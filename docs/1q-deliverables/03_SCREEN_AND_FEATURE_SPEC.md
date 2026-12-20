# 03. 1Q 화면 · 기능 정의서 (`1Q-L1` · `1Q-L3`, 실화면·팝업 캡처 전면 수록)

> **연계 4DX 선행지표**: **`1Q-L1`** (설계·보안 산출물 문서화) · **`1Q-L3`** (유관부서 실화면 30분 시연)  
> **캡처 기준**: 격리 로컬 서버(`http://localhost:4173` + `--spring.profiles.active=ci`, `1440x900`)에서 Playwright(`scripts/capture-1q-docs.mjs`)로 직접 캡처한 실제 화면 32종 수록.

---

## 목차 (15대 화면 · 팝업 그룹)

1. [인증·보안·접속로그 (01~06)](#1-인증보안접속로그)
2. [전사 대시보드·기초정보 (07~11)](#2-전사-대시보드기초정보)
3. [클레임 취합·공지 (12~14)](#3-클레임-취합공지)
4. [표준 컴포넌트·파일·API 문서 (15)](#4-표준-컴포넌트파일api-문서)

---

## 1. 인증·보안·접속로그

### 1.1 로그인 화면 (`SCR-1Q-01`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-01` / `/` (비로그인 진입) / `frontend/src/LoginPage.jsx`
- **접근 권한**: 비로그인 공개 (로그인 성공 후 `ROLE_*` 동적 권한 로드)
- **업무 효율 개선 포인트**: Spring Session JDBC(`QMS_SESSION_V2`) + First-Party 쿠키(`SameSite=Lax`)로 시크릿 창·새로고침(`F5`) 시에도 세션 단절 없는 즉시 업무 재개 지원.

![로그인 화면](./screenshots/01_login_page.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 로그인 폼 | 아이디 / 비밀번호 입력창 | `username`, `password` (state) | 필수 입력, 비밀번호 마스킹 |
| 오류/잠금 배너 | 실패 횟수 & 잠금 안내 | `LoginPage.failedCount` / 서버 `401`/`429` JSON | 5회 실패 시 계정 잠금 및 재설정 링크 노출(`admin` 제외) |
| 보조 링크 | 회원가입·비밀번호 재설정·아이디 찾기 | 모달 상태 토글 | 하단 3분할 링크 버튼 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `로그인` 제출 | 세션 인증 후 `/api/auth/me` 조회 → `passwordResetRequired`면 강제 변경 모달 오픈 | `POST /api/auth/login`, `GET /api/auth/me` | `RateLimitFilter` 20/m, IP 실패 캐시 429 차단 |

---

### 1.2 회원가입 신청 팝업 — 본사 & 협력 제조사 코드 인증 (`SCR-1Q-02`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-02` / 로그인→`회원가입하기` / `frontend/src/SignUpModal.jsx`
- **접근 권한**: 비로그인 공개 (전체 제조사 목록은 **원천 비공개**)
- **업무 효율 개선 포인트**: 제조사 목록 노출 취약점을 제거하고, 회사 식별코드 인증 통과 시 해당 회사의 부서 목록만 자동 바인딩해 가입 오선택 제거.

![회원가입 본사 부서 로드](./screenshots/02a_signup_hq_modal.png)
![회원가입 협력 제조사 식별코드 인증](./screenshots/02b_signup_mfr_modal.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 소속 선택 | 본사 / 협력 제조사 탭 | `POST /api/auth/verify-company` | 본사 선택 시 등록 부서 자동 로드; 제조사 선택 시 식별코드 입력 필수 |
| 가입 정보 | 아이디(중복체크), 비밀번호(복잡도), 성명, 이메일, 연락처, 부서 | `RegisterRequestDto` | 영문·숫자·특수문자 포함 8~64자 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `확인` (식별코드 인증) | 코드/초대토큰 검증 후 단일 회사명·부서 목록 반환 | `POST /api/auth/verify-company` | `RateLimitFilter` 10/m, 무효 코드 시 단일 에러 메시지 |
| `가입 신청` | BCrypt 해싱 + 이메일 인증 토큰 발송 + 관리자 승인 대기 등록 | `POST /api/auth/register` | 이메일 인증 완료 전 로그인 `DisabledException` 차단 |

---

### 1.3 아이디 찾기 & 비밀번호 재설정 팝업 (`SCR-1Q-03`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-03` / 로그인→`아이디 찾기` / `비밀번호 재설정` / `FindPasswordModal.jsx`, `PasswordResetModal.jsx`, `ChangePasswordModal.jsx`
- **접근 권한**: 비로그인 공개 (강제 변경 모달은 임시 비밀번호 로그인 직후 표시)
- **업무 효율 개선 포인트**: 관리자 수동 초기화 요청 대기 없이 3단계 본인인증(계정 확인 → 6자리 코드 → 새 비밀번호 & 잠금 해제)으로 자가 복구.

![아이디 찾기 팝업](./screenshots/03a_find_password_modal.png)
![비밀번호 재설정 팝업](./screenshots/03b_password_reset_modal.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 본인확인 | 아이디, 성명, 이메일, 휴대폰 | `FindPasswordRequestDto`, `PasswordResetDto` | 마스킹된 연락처 반환, 계정 존재 유무 유추 방지 동일 안내 |
| 3단계 위저드 | 계정 확인 → 인증번호(3분 타이머) → 새 비밀번호 | `checkUser`, `sendCode`, `verifyCode`, `confirmReset` | 1회용 `resetToken` 발급 후 잠금 동시 해제 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `임시 비밀번호 발급` | 회원 정보 일치 시 이메일 발송 | `POST /api/auth/find-password` | 정보 불일치 시에도 동일 응답 메시지 반환 |
| `인증번호 발송` / `변경` | 6자리 OTP 검증 후 비밀번호 변경 | `POST /api/auth/password-reset/*` | 복잡도 8~64자 미달 시 저장 차단 |

---

### 1.4 사용자 승인 관리 화면 (`SCR-1Q-04`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-04` / `users` / `frontend/src/UserManagementPage.jsx`
- **접근 권한**: `ROLE_ADMIN` (`@perm.can('users', 'VIEW'/'EDIT')`)
- **업무 효율 개선 포인트**: 이메일 인증 여부, 계정 잠금(`locked`), 승인 대기 상태를 한 눈에 식별하고 원클릭 승인·잠금해제·임시비밀번호 발송 수행.

![사용자 승인 관리 화면](./screenshots/04_user_management_page.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 검색·필터 | 이름, 소속회사, 부서, 역할 | `GET /api/admin/users` (`UserResponseDto`) | 패스워드 해시 제외 DTO 응답 |
| 사용자 그리드 | ID, 성명, 소속, 부서, 이메일, 권한, 인증/승인/잠금 상태 | `AG-Grid` (`rowHeight=54`) | 상태 배지(승인대기/활성/잠금) |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `승인` / `잠금해제` / `역할변경` | 계정 활성화·잠금해제·권한 변경 + 감사로그/캐시 무효화 | `POST /api/admin/users/{id}/approve`, `PUT /api/admin/users/{id}/role` 등 | `@perm.can('users', 'EDIT')` 필수 |

---

### 1.5 권한 관리 화면 & 권한 설정 매트릭스 팝업 (`SCR-1Q-05`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-05` / `roles` / `frontend/src/RoleManagementPage.jsx`
- **접근 권한**: `ROLE_ADMIN` (`@perm.can('roles', 'VIEW'/'EDIT')`)
- **업무 효율 개선 포인트**: 코드 수정·재배포 없이 UI 매트릭스에서 역할별 메뉴 조회/편집/삭제(`VIEW`/`EDIT`/`DELETE`)와 세부 기능 권한을 즉시 ON/OFF 제어.

![권한 관리 화면](./screenshots/05a_role_management_page.png)
![권한 설정 매트릭스 팝업](./screenshots/05b_role_permission_modal.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 역할 그리드 | 역할 키(`ROLE_*`), 표시명, 설명, 시스템 역할 여부 | `GET /api/admin/roles` (`Role`) | 시스템 기본 역할 삭제 보호 |
| 권한 매트릭스 팝업 | 좌측 역할 정보 + 우측 메뉴·액션 체크박스 표 | `allowedMenus` JSON, `allowedPermissions` JSON | `ModalPortal` (`document.body`, `zIndex>=1300`) 최상위 렌더링으로 사이드바 가림 없음 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `신규 권한 등록` / 행 `수정` | 역할 권한 매트릭스 팝업 오픈 | - | `canEdit` 체크 |
| `저장` | 메뉴/기능 JSON 저장 및 서버 `PermissionService` 캐시 즉시 무효화 | `POST /api/admin/roles`, `PUT /api/admin/roles/{id}` | `@perm.can('roles', 'EDIT')` |

---

### 1.6 사용자 접근 로그 & 시스템 변경 이력 화면 (`SCR-1Q-06`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-06` / `accessLogs`, `logs` / `AccessLogPage.jsx`, `LogManagementPage.jsx`
- **접근 권한**: `ROLE_ADMIN` (`@perm.can('accessLogs'|'logs', 'VIEW')`)
- **업무 효율 개선 포인트**: 로그인/페이지 이동 추적과 주요 엔티티(품목·제조사·브랜드) 변경 전/후 JSON 및 `SHA-256` 무결성 해시를 실시간 감사.

![사용자 접근 로그](./screenshots/06a_access_log_page.png)
![시스템 변경 이력](./screenshots/06b_audit_log_page.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 조회 조건 | 기본 3개월(`DEFAULT_RANGE_MONTHS=3`) + 빠른 프리셋 + 키워드 | `GET /api/logs/access`, `GET /api/admin/logs` | `PageableUtils.clamp` 페이징 |
| 로그 그리드 | 일시, 계정, 액션(`LOGIN`/`PAGE_MOVE`/`CREATE`/`UPDATE`), IP, 변경 상세 | `AccessLog`, `AuditLog` | `AuditLog` 물리 삭제 API 전면 제거(불변 보존) |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `조회` / `복원` | 기간·키워드 페이징 조회 및 과거 스냅샷 복원 | `GET /api/admin/logs`, `POST /api/admin/logs/{logId}/restore` | 복원은 `@perm.can('logs', 'EDIT')` 필요 |

---

## 2. 전사 대시보드·기초정보

### 2.1 시스템 대시보드 (`SCR-1Q-07`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-07` / `dashboard` / `frontend/src/DashboardPage.jsx`
- **접근 권한**: 로그인 전체 (`ROLE_MANUFACTURER`는 자사 연관 집계만 표시)
- **업무 효율 개선 포인트**: 품목·제조사·입고·감리·클레임 핵심 KPI 및 전사 공지를 로그인 직후 1개 화면에 요약 제공.

![시스템 대시보드](./screenshots/07_dashboard_page.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| KPI & 차트 | 전사/자사 품질 현황 카드 및 차트 | `GET /api/dashboard`, `GET /api/dashboard/stats` | `useDataLoading` 2프레임 로딩 후 차트 렌더링 |
| 공지 위젯 | 활성 전체공지 배너 | `GET /api/announcements/active` | 대상 역할/제조사 맞춤 공지 노출 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| KPI 카드/바로가기 클릭 | 해당 업무 탭(제품/클레임 등) 즉시 이동 | `onNavigate` | 권한 미보유 메뉴 자동 숨김 |

---

### 2.2 제품코드 마스터 · 신규 등록 · 상세 드로어 · 포장사양서 (`SCR-1Q-08`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-08` / `products` / `ProductListPage.jsx`, `ProductDrawer.jsx`
- **접근 권한**: 조회 인증 (`ROLE_MANUFACTURER` 자사 품목만), 등록/수정 `ADMIN`/`QUALITY`/`RESPONSIBLE_SALES` or `MENU_PRODUCTS_EDIT`
- **업무 효율 개선 포인트**: 품목 기본정보, 3개 시트 포장사양서(채널 기준 자동 연동), 공간비율 검증, 성적서 및 3D 시뮬레이션을 단일 드로어에 통합(조회·취합 45분 → 10분 단축 핵심).

![제품코드 마스터 화면](./screenshots/08a_product_list_page.png)
![신규 제품 등록 드로어](./screenshots/08b_product_create_drawer.png)
![제품 상세/수정 드로어](./screenshots/08c_product_detail_drawer.png)
![포장사양서 탭](./screenshots/08d_product_packaging_spec_tab.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 마스터 그리드 | 품목코드, 국/영문명, 브랜드, 제조사, 채널, 치수/상태, 포장재 요약 | `GET /api/products` (`ProductSummaryRecord`) | MDI 탭 전환 시 `tabStateStore('products')` 상태 영구 보존 |
| 상세/포장사양서 | 기본정보 + 탭(`상세 정보`, `포장재 정보 및 사양서`, `공간비율`, `시험성적서`) | `GET /api/products/{id}`, `GET /api/packaging-specs/product/{productId}` | 하위 탭 Lazy Loading + 채널 기준 자동 매핑 + `@Version` 충돌 방지 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `+ 신규 제품 등록` / 행 더블클릭 | `ProductDrawer` 오픈 (등록/수정 모드) | `GET /api/products/check-duplicate/{itemCode}` | `ROLE_USER` 쓰기 차단, `ROLE_MANUFACTURER` 타사 403 |
| `저장하기` / `Excel` / `PDF` | 마스터+사양서 일괄 저장 및 엑셀·PDF 사양서 다운로드 | `POST/PUT /api/products`, `GET /api/packaging-specs/{id}/export/*` | `useNavigationGuard` 미저장 이탈 경고 지원 |

---

### 2.3 제조사 정보 관리 & 등록/상세 드로어 (`SCR-1Q-09`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-09` / `manufacturers` / `ManufacturerManagementPage.jsx`, `ManufacturerDrawer.jsx`
- **접근 권한**: 사내 권한 조회/관리 (`ROLE_MANUFACTURER` 본인 회사 1건만 조회)
- **업무 효율 개선 포인트**: 제조사별 **식별코드(`identificationCode`)** 관리, 스코어카드 등급 산출, 첨부파일 관리를 일원화.

![제조사 정보 관리](./screenshots/09a_manufacturer_management_page.png)
![제조사 등록/상세 드로어](./screenshots/09b_manufacturer_detail_drawer.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 제조사 그리드 | 제조사명, 구분, **식별코드**, 담당자, 연락처, 이메일, 활성여부 | `GET /api/manufacturers` (`Manufacturer`) | 비로그인 요청 `401` 차단 |
| 상세 드로어 | 기본정보 + 식별코드 확인 + 첨부파일 목록 | `ManufacturerDrawer` | `SaveConfirmModal` 저장 확인 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `신규 제조사 등록` / `저장` | 식별코드·담당자 저장 및 기본 부서 자동 시딩 | `POST/PUT /api/manufacturers` | `setId(null)` Mass Assignment 방어 |

---

### 2.4 유통 채널 관리 & 채널 상세 드로어 (`SCR-1Q-10`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-10` / `salesChannels` / `SalesChannelManagement.jsx`
- **접근 권한**: 조회 인증, 등록/수정 `ADMIN`/`QUALITY_TEAM`
- **업무 효율 개선 포인트**: 채널별(올리브영/쿠팡/일본/EU 등) 팔레트 한도·소비기한 표기법·각대·스티커 규정을 기준정보화해 포장사양서·생산감리에 자동 전파.

![유통 채널 관리 화면](./screenshots/10a_sales_channel_page.png)
![유통 채널 등록/수정 드로어](./screenshots/10b_sales_channel_drawer.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 채널 그리드 | 채널명, 채널코드, 팔레트 규격, 적재 높이 한도, 스티커 필수 여부 | `GET /api/admin/master-data/sales-channels` | 소프트 삭제 필터 적용 |
| 상세 드로어 | 단품/기획세트 탭, 특이사항 카테고리, 예시 스티커 업로드·미리보기 | `SalesChannel` | 스티커 이미지 미리보기 모달 연동 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `신규 채널 등록` / `수정` / `삭제` | 채널 포장 규칙 및 특이사항 CRUD | `POST /api/admin/master-data/sales-channels`, `DELETE /{id}` | 삭제는 `ROLE_ADMIN` 전용 |

---

### 2.5 BOM 유형 · 구성품 BOM · 포장재 조회 · 브랜드 관리 (`SCR-1Q-11`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-11` / `bomCategories`, `bomMaster`, `productBomInquiry`, `brands` / `BomCategoryManagementPage.jsx`, `BomMasterPage.jsx`, `ProductBomInquiryPage.jsx`, `BrandManagementPage.jsx`
- **접근 권한**: 메뉴별 `@perm.can` 및 관리자/품질 권한
- **업무 효율 개선 포인트**: 부자재 마스터 표준화 및 EU PPWR 규제 대응용 품목별 포장재 BOM 통합 검색·엑셀 추출 즉시 제공.

![BOM 유형 설정](./screenshots/11a_bom_categories_page.png)
![구성품 BOM 마스터](./screenshots/11b_bom_master_page.png)
![제품코드별 포장재 조회](./screenshots/11c_product_bom_inquiry_page.png)
![브랜드 마스터 관리](./screenshots/11d_brand_management_page.png)

| 화면 | 핵심 표시 항목 | 호출 API | 특징·권한 |
|---|---|---|---|
| `BOM 유형 설정` | 유형 코드, 유형명, 활성 상태 | `/api/admin/bom-categories` | Soft/Hard 삭제 분리 (`ROLE_ADMIN`) |
| `구성품 BOM 마스터` | BOM 코드, 분류, 재질, 규격, 중량, 공급사 | `/api/admin/master-data/materials` | 조건부 서식 및 MDI 탭 상태 보존 |
| `제품코드별 포장재 조회` | 품목코드, 재질 구분(단일/복합), BOM 요약, 엑셀 내보내기 | `/api/packaging-specs/product-bom-summary` | 다중 필터 통합 검색 |
| `브랜드 마스터 관리` | 브랜드명, 유형, 등록 활성 제품 수(`@Formula`) | `/api/brands` | `@Cacheable("brands")` 캐시 연동 |

---

## 3. 클레임 취합·공지

### 3.1 클레임 조회/입력 · 상세 드로어 · 알림 메일 미리보기 (`SCR-1Q-12`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-12` / `claims` / `ClaimManagementPage.jsx`, `ClaimDrawer.jsx`
- **접근 권한**: 사내 조회/등록 (`ROLE_MANUFACTURER`는 `sharedWithManufacturer=true` & 자사 건만 조회·회신)
- **업무 효율 개선 포인트**: 클레임 접수·원인분석·제조사 공유·회신 보고서·알림 메일을 1개 드로어에서 완결하고, **`ManufacturerRecipientAutocomplete`로 타사 오발송을 원천 차단**.

![클레임 조회 및 입력](./screenshots/12a_claim_management_page.png)
![클레임 상세/등록 드로어](./screenshots/12b_claim_detail_drawer.png)
![클레임 알림 메일 발송 미리보기](./screenshots/12c_claim_mail_preview_modal.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 검색·그리드 | 발생기간(기본 **3개월**), 품목코드, LOT, 국가, 제조사 공유여부, 진행상태 | `GET /api/claims/paged` (`Claim`) | MDI 탭 전환 시 `tabStateStore('claims')` 유지 |
| 상세 드로어 | 접수정보, 제조사 원인분석/대책, 회신 파일(PNG/PDF), 메일 템플릿 | `GET /api/claims/{id}`, `POST /api/claims/{id}/upload-response` | 미저장 가드(`claim_drawer`) + 임시저장(`useFormDraft`) |
| 메일 미리보기 모달 | `받는 사람` (**대상 제조사 소속 한정 자동완성**), 제목, HTML 렌더링 본문 | `GET /api/claims/{id}/email-preview` | 타 제조사 이메일 감지 시 빨간 Chip 경고 및 발송 차단 |

| 버튼/이벤트 | 처리 로직 | 호출 API | 권한·예외 처리 |
|---|---|---|---|
| `+ 신규 클레임 접수` / `저장하기` | 필수값 검증 및 등록/수정 + 감사이력 | `POST/PUT /api/claims` | 제조사 공유 전 비공개 건 타사 열람 403 차단 |
| `메일 발송하기` → `확인 및 발송` | 미리보기 HTML 확인 후 비동기 발송 + 메일이력 기록 | `POST /api/claims/{id}/send-email` | `RateLimitFilter` 10/m 적용 |

---

### 3.2 클레임 대시보드 (`SCR-1Q-13`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-13` / `claimDashboard` / `frontend/src/ClaimDashboardPage.jsx`
- **접근 권한**: `canView('claimDashboard')` (`ROLE_MANUFACTURER` 자사 기준 집계)
- **업무 효율 개선 포인트**: 월별·제조사별·유형별 클레임 추이를 드릴다운 차트·모달로 시각화해 1Q 현업 주간 보고 취합 자동화.

![클레임 대시보드](./screenshots/13_claim_dashboard_page.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 필터 & 요약 카드 | 기간(기본 3개월/프리셋), 제조사, 발생/종결/치명 건수 | `/api/claims` / 대시보드 집계 | Recharts 막대/추세 차트 |
| 드릴다운 모달 | 월/카테고리 클릭 시 상세 클레임 목록·건별 팝업 | `ClaimListModal`, `ClaimDetailModal` | `StandardWorkspaceDrawer` 연계 |

---

### 3.3 전체공지 · 공지 등록 드로어 · 메일 발송 미리보기 (`SCR-1Q-14`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-14` / `announcements` / `AnnouncementManagementPage.jsx`
- **접근 권한**: `@perm.can('announcements', 'VIEW'/'EDIT'/'DELETE')`
- **업무 효율 개선 포인트**: 전사/제조사/부서 타깃팅 공지 작성·예상 수신자 미리보기·HTML 일괄 메일 발송을 단일 화면에서 수행.

![전체공지 관리 화면](./screenshots/14a_announcement_management_page.png)
![공지 등록/수정 드로어](./screenshots/14b_announcement_drawer.png)
![공지 메일 발송 미리보기](./screenshots/14c_announcement_mail_preview_modal.png)

| 영역 | 항목명 | 데이터 출처(API/필드) | 표시 형식·규칙 |
|---|---|---|---|
| 공지 그리드 | 일련번호(`ANC-YYYYMMDD-000`), 분류, 대상 구분, 발송 상태, 작성일시 | `GET /api/announcements` (`Announcement`) | 선택 일괄 발송/엑셀 내보내기 지원 |
| 공지 드로어 & 메일 모달 | 제목, 리치 본문, 대상(전체/역할/제조사/부서), 수신자 미리보기 | `POST/PUT /api/announcements`, 메일 발송 API | `XssSanitizer` 정제 + 타사 혼입 확인 |

---

## 4. 표준 컴포넌트·파일·API 문서

### 4.1 공통 파일 미리보기 팝업 (`CommonFilePreviewModal`) & OpenAPI 명세 센터 (`SCR-1Q-15`)
- **화면 ID / 경로 / 소스**: `SCR-1Q-15` / `CommonFilePreviewModal.jsx`, `apiDocs` (`ApiDocsPage.jsx`)
- **접근 권한**: 파일 미리보기(`/uploads/**` 인증 + IDOR 격리), API 명세 센터(**`ROLE_ADMIN` 전용**)
- **업무 효율 개선 포인트**: 첨부 성적서·클레임 보고서·스티커 이미지를 페이지 이탈 없이 즉시 확인하고, 사내 개발팀 이관 시 관리자 브라우저에서 6개 도메인 그룹(`587` API) 명세와 JSON 스키마를 즉시 탐색.

![공통 파일 미리보기 팝업](./screenshots/15a_common_file_preview_modal.png)
![API 문서 및 OpenAPI 명세 센터](./screenshots/15b_api_docs_page.png)

| 화면/모달 | 핵심 표시 항목 | 호출 API / 보안 통제 | 비고 |
|---|---|---|---|
| `CommonFilePreviewModal` | 파일 제목, 이미지/PDF 뷰어, `원본 저장`, `✕`/`ESC` 닫기 | `GET /uploads/**` (`FileServingController`: `401`/`403` IDOR·`nosniff`) | `zIndex: 99999` 오버레이 |
| `ApiDocsPage` (`apiDocs`) | 좌측 6개 OpenAPI 그룹 + 우측 메서드/태그 필터 + `EndpointRow` 펼침 JSON 미리보기 | `GET /v3/api-docs/{group}` (`SecurityConfig`: `hasRole('ADMIN')`) | 클라이언트 메모리 캐시로 그룹 전환 0ms |
