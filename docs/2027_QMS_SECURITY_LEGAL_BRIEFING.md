# 외부 제작 QMS 보안 · 법무 · 사내 이관 안전성 검증 브리핑

> **문서 성격**: 사내 개발팀 · 법무보안팀 검증 미팅 제출용 (Fact & Source Code Line Evidence)  
> **대상 시스템**: QMS/IMS (Spring Boot 3.4.13 + Java 17 + PostgreSQL 17 + React 18 + AG-Grid v35)  
> **작성 기준일**: 2026-12-15 (실제 저장소 코드베이스 라인 단위 실측 기반)

---

## 1. 핵심 요약 (Executive Summary) — Zero External Footprint 전환 계획

현재 외부 클라우드(Hugging Face Spaces + Cloudflare Pages + Supabase)에 배포되어 있는 환경은 **기능·성능·UI/UX 사전 검증을 위한 가상 더미 데이터(`seed-dummy-data`) 프로토타입**입니다.  
사내 도입 시 다음 3단계에 따라 **외부 환경 데이터 잔류를 0(Zero External Footprint)**으로 만든 뒤 사내 망·서버로 100% 이관합니다.

1. **사내 자산 귀속 (1Q 내 완료)**:
   - 소스코드 저장소(Git), 컨테이너 이미지(`Dockerfile`), PostgreSQL 17 DB, 파일 스토리지, CI/CD 파이프라인(`deploy.yml`) 전체를 사내 Git 및 사내 서버/DB로 이관합니다.
   - `Dockerfile:1-51` 기반 멀티스테이지 빌드 + `Flyway` 168개 SQL 마이그레이션(`V2__...` ~ `V164__...`)으로 특정 클라우드 벤더 종속 없이 단일 실행으로 사내 환경에 동일하게 구축됩니다.
2. **외부 데이터 완전 분리 및 더미 데이터 정책**:
   - 외부 검증 환경에는 실제 회사 영업비밀·고객·거래처 실데이터를 적재하지 않았으며, 운영 프로파일에서는 더미 시딩을 비활성화(`application-prod.properties:112`, `app.init.seed-dummy-data=false`)하도록 분리되어 있습니다.
3. **외부 환경 완전 폐기**:
   - 사내 개발팀·법무보안팀 검증 및 사내 이관 완료 직후 외부 프로토타입(Hugging Face Space, Cloudflare Pages 프로젝트, 외부 테스트 DB/버킷, API 키)을 일괄 삭제·회수합니다.

---

## 2. 파트 A — 법무 · 정보보안팀 검증표

### 2.1 데이터 주권 · 보안 격리 · 개인정보 · 감사 추적 검증표

| 검증 영역 | 사내/법무 우려 사항 | 시스템 내 구현 통제 및 안전 메커니즘 | 실제 코드 증빙 (`파일명:라인`) |
|---|---|---|---|
| **1. 외부 서버 데이터 잔류 & DB 이식성** | 외부 클라우드(HF/Supabase)에 사내 DB나 소스가 종속되어 이관이 어렵거나 잔류할 수 있음 | - 비벤더 표준 `maven:3.9-eclipse-temurin-17` / `eclipse-temurin:17-jre` Docker 이미지 사용, **비루트(`qmsuser`) 계정**으로 컨테이너 실행<br>- `application-prod.properties`에서 모든 DB·스토리지·API 키를 환경변수(`${SPRING_DATASOURCE_URL}` 등)로 외부 주입<br>- 표준 **PostgreSQL 17** + **168개 Flyway SQL**(`V2`~`V164`)로 사내 온프레미스/프라이빗 클라우드 DB로 즉시 재구축 가능 | - `Dockerfile:3, 19, 31, 43, 51`<br>- `application-prod.properties:3-15, 79-90, 112-113`<br>- `backend/src/main/resources/db/migration/` (168개 SQL) |
| **2. 거래처(제조사) 목록 유출 & 회원가입 보안** | 로그인하지 않은 외부인이 회원가입 화면 등에서 당사 협력 제조사 전체 목록을 열람할 수 있음 | - 전체 제조사 조회 API `GET /api/manufacturers`는 `@PreAuthorize("isAuthenticated()")` 및 `userDetails == null` 시 **401 차단**<br>- 회원가입 시 전체 목록 내려주지 않고, **`POST /api/auth/verify-company`** 에서 본사(`HQ`) 또는 **회사 식별코드/초대 토큰 인증(`resolveVerifiedManufacturer`)**을 통과한 단일 회사·부서만 반환<br>- 무효 코드 시 계정/코드 존재 여부를 유추할 수 없도록 단일 에러 메시지 반환 + **`RateLimitFilter` 분당 10회 속도 제한** 적용 | - `ManufacturerController.java:41-49`<br>- `AuthController.java:65-69`<br>- `AuthService.java:77, 87-139`<br>- `RateLimitFilter.java:149-152`<br>- `SecurityConfig.java:140-142` |
| **3. 제조사 IDOR 수평 격리 & 메일 타사 오발송 차단** | 협력 제조사 계정(`ROLE_MANUFACTURER`)이 URL/ID 변조(IDOR)로 타사 품목·포장사양서·클레임·감리를 열람하거나, 사내 담당자가 메일 발송 시 타사 담당자에게 오발송할 수 있음 | - **포장사양서**: `canAccessProduct()`에서 `ROLE_MANUFACTURER`의 소속 회사명과 품목 제조사 일치 여부를 대조해 불일치 시 **403 Forbidden** 반환<br>- **제품/클레임/생산감리/제조사**: 컨트롤러·서비스 계층에서 `ROLE_MANUFACTURER`의 회사 필터를 서버 측에서 강제 주입(클레임은 `sharedWithManufacturer=true`인 자사 공유 건만 조회 허용)<br>- **메일 타사 오발송 차단**: `ManufacturerRecipientAutocomplete`가 선택된 제조사 소속(+ 선택적 사내 담당자)만 후보에 노출하고, 타 제조사 이메일 입력 시 **즉시 경고(`onCrossVendorChange`)** 및 발송 전 차단 | - `PackagingSpecificationController.java:49-84, 122-130`<br>- `ProductController.java:33-36`<br>- `ClaimController.java:28-33, 65-144`<br>- `ProductionAuditController.java:22-64`<br>- `ManufacturerService.java:25, 31`<br>- `ManufacturerRecipientAutocomplete.jsx:5-13, 106-120` |
| **4. 첨부파일(/uploads/**) 무단 접근 차단** | 성적서·클레임 보고서·감리 사진 URL(`/uploads/**`)에 비로그인자나 타 제조사가 직접 URL로 접근할 수 있음 | - `FileServingController`에서 `SecurityContextHolder` 인증 여부를 직접 검증하여 비로그인 요청 시 **`401 Unauthorized`** 즉시 차단<br>- `ROLE_MANUFACTURER` 요청 시 `canManufacturerAccessFile()`로 내부 경로(`/dms/`, `/audits/internal/`, `/internal/`, `/users/`, `/feedback/`, `/bug-reports/`) 및 타 제조사명 포함 경로 접근을 **`403 Forbidden`** 차단<br>- `..` / 절대경로 정규화 검사로 **Path Traversal 공격 403 차단**, `X-Content-Type-Options: nosniff`·CSP(`default-src 'none'`) 헤더 적용 | - `FileServingController.java:67-115, 170-180, 220-250`<br>- *(참고: `SecurityConfig.java:129`는 서블릿 필터 통과 후 컨트롤러 내부 인증·IDOR·경로 차단 로직에서 401/403을 집행하는 구조)* |
| **5. 개인정보 보호 · 암호화 · 감사 추적 & Part 11** | 민감 정보 저장, 비밀번호 정책, 접속/변경 이력 보존 및 위변조 방지 통제 필요 | - **민감 데이터 암호화**: `EncryptionUtil`에서 매 암호화마다 `SecureRandom` 12바이트 IV 기반 **`AES/GCM/NoPadding`(128비트 태그)** 적용(키 16자 미만 시 기동 차단)<br>- **비밀번호 보안**: `BCryptPasswordEncoder` 단방향 해싱, 영문·숫자·특수문자 포함 8~64자 강제, **로그인 5회 실패 시 계정 잠금 + IP당 15분 캐시 기반 429 차단**, 동시 세션 최대 5개(`migrateSession()` 세션 고정 방어)<br>- **불변 감사추적 & 보존주기**: `AuditLog`에 `SHA-256` 무결성 해시(`record_hash`) 기록 및 영구 불변 보존; 트래픽성 접속 로그는 `AccessLogRetentionScheduler`로 기본 90일 경과 데이터 분리 정리<br>- **전자서명**: 21 CFR Part 11 §11.200 비밀번호 **2차 재인증 + SHA-256 해시** 검증 | - `EncryptionUtil.java:30-80, 140-145`<br>- `SecurityConfig.java:166-170, 252-255`<br>- `AuthService.java:170-187, 466-495`<br>- `CustomAuthenticationFailureHandler.java:49-109`<br>- `AuditLog.java:18-100`<br>- `AccessLogRetentionScheduler.java:15-56`<br>- `OfficialRecordPolicyController.java:21-84`<br>- `OfficialRecordPolicyService.java:73-91` |

### 2.2 오픈소스 라이선스 전수 점검표 (`backend/pom.xml` · `frontend/package.json`)

> **핵심 점검 결과 요약**:
> - **프론트엔드(`frontend/package.json`)**: 15개 런타임 의존성 **전부 MIT 또는 (MPL-2.0 / Apache-2.0)** 계열이며 **GPL/AGPL 패키지 0건**입니다. 과거 취약점(`xlsx` SheetJS)도 이미 완전 제거되었으며 `npm audit --omit=dev` 취약점 **0건**입니다.
> - **백엔드(`backend/pom.xml`) — 법무 필수 확인 1건 발견**: 대부분 Apache-2.0 / MIT / BSD 계열이나, **PDF 생성용 `com.itextpdf:itextpdf:5.5.13.3` (`backend/pom.xml:93-97`)가 AGPLv3 라이선스**에 해당합니다. 사내 이관 전 또는 1Q 내 **OpenPDF (`LGPL/MPL`)** 또는 **Apache PDFBox (`Apache-2.0`)**로 교체하는 것을 권장합니다.

#### (1) 백엔드 주요 의존성 (`backend/pom.xml:38-170`)

| 의존성 (`groupId:artifactId`) | 버전 / 위치 | 용도 | 라이선스 | GPL/AGPL 위험도 & 조치 |
|---|---|---|---|---|
| `spring-boot-starter-*` (JPA, Security, Web, Actuator, Mail, Cache, Validation) | `3.4.13` (`pom.xml:8, 39-53, 83-85, 100-102, 124-126`) | 웹/보안/DB/메일 프레임워크 | **Apache-2.0** | 없음 (상업/사내 이용 가능) |
| `org.postgresql:postgresql` | Boot managed (`pom.xml:56-59`) | PostgreSQL 17 JDBC 드라이버 | **BSD-2-Clause** | 없음 |
| `com.h2database:h2` | Boot managed (`pom.xml:61-64`) | CI 격리 테스트용 인메모리 DB | **MPL-2.0 / EPL-1.0** | 없음 (CI 테스트 전용) |
| `org.projectlombok:lombok` | `1.18.34` (`pom.xml:35, 66-70`) | 컴파일 타임 코드 생성 (`optional=true`) | **MIT** | 없음 |
| `org.apache.poi:poi-ooxml` | `5.2.3` (`pom.xml:88-91`) | 엑셀(`.xlsx`) 사양서·품질서식 입출력 | **Apache-2.0** | 없음 |
| **`com.itextpdf:itextpdf`** | **`5.5.13.3` (`pom.xml:94-97`)** | 포장사양서 PDF 생성 (`PackagingSpecExportService.java:11-20, 1754` 단 1곳) | **AGPLv3** | **⚠️ 주의 필요 (사내 웹 제공 시에도 소스 공개 의무 발생 가능) → OpenPDF(LGPL/MPL) 또는 Apache PDFBox(Apache-2.0) 교체 권고** |
| `com.github.ben-manes.caffeine:caffeine` | Boot managed (`pom.xml:104-106`) | 인메모리 캐시 / RateLimit 버킷 | **Apache-2.0** | 없음 |
| `com.amazonaws:aws-java-sdk-s3` | `1.12.650` (`pom.xml:110-113`) | S3 호환 파일 스토리지 연동 | **Apache-2.0** | 없음 |
| `org.apache.tika:tika-core` | `2.9.1` (`pom.xml:117-120`) | 업로드 파일 실제 MIME 매직넘버 검증 | **Apache-2.0** | 없음 |
| `org.flywaydb:flyway-*` | Boot managed (`pom.xml:130-136`) | DB 스키마 버전 마이그레이션 | **Apache-2.0** | 없음 |
| `org.springframework.session:spring-session-jdbc` | Boot managed (`pom.xml:140-142`) | JDBC 세션 영속 저장 | **Apache-2.0** | 없음 |
| `org.jsoup:jsoup` | `1.16.1` (`pom.xml:146-149`) | XSS 정제 (`XssSanitizer`) 및 규제 크롤링 | **MIT** | 없음 |
| `com.github.vladimir-bukhtoyarov:bucket4j-core` | `7.6.0` (`pom.xml:159-162`) | 토큰 버킷 기반 API Rate Limiting | **Apache-2.0** | 없음 |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | `2.8.5` (`pom.xml:166-169`) | OpenAPI 3 / Swagger UI 생성 | **Apache-2.0** | 없음 |

#### (2) 프론트엔드 런타임 의존성 (`frontend/package.json:14-30` · `node_modules` 실측)

| 패키지 (`frontend/package.json`) | 설치 버전 | 용도 | 실측 라이선스 | GPL/AGPL 위험도 |
|---|---|---|---|---|
| `react`, `react-dom` | `18.3.1` | UI 코어 라이브러리 | **MIT** | 없음 |
| `@mui/material`, `@mui/x-date-pickers`, `@emotion/react`, `@emotion/styled` | `7.3.9` / `8.27.2` / `11.14.0` / `11.14.1` | UI 컴포넌트 · 날짜 선택기 · CSS-in-JS | **MIT** | 없음 |
| `ag-grid-community`, `ag-grid-react` | `35.1.0` | 엔터프라이즈 데이터 그리드 (Community 에디션) | **MIT** | 없음 |
| `axios`, `dayjs`, `react-toastify`, `recharts`, `three`, `html2canvas` | `1.22.0` / `1.11.20` / `11.0.5` / `3.8.0` / `0.185.1` / `1.4.1` | HTTP 클라이언트 / 날짜 / 토스트 / 차트 / 3D / 캡처 | **MIT** | 없음 |
| `dompurify` | `3.5.1` | 클라이언트 HTML XSS 새니타이즈 | **MPL-2.0 OR Apache-2.0** | 없음 |
| *(개발 전용 `devDependencies`)* `@playwright/test`, `playwright`, `@vitejs/plugin-react`, `vite` | `1.65.1` / `4.0.0` / `4.3.9` | 빌드 및 자동 E2E 테스트 (런타임 번들 미포함) | **Apache-2.0 / MIT** | 없음 |

### 2.3 법무팀 · COO Staff 최종 의사결정 확인란

| 확인 항목 | 사내 결정 필요 사항 | 권고안 | 확인 / 서명 |
|---|---|---|---|
| 1. **개인정보 및 로그 보관주기** | 회원 탈퇴·퇴사자 개인정보 파기 주기 및 트래픽 접속 로그(`app.log.retention-days`) 보관 연한 확정 | 트래픽 접속 로그 `90일` (`AccessLogRetentionScheduler.java:29`), GMP/ISO 감사추적(`AuditLog`)·공식기록 `10년+` 영구 불변 보존 | [ ] 확정 |
| 2. **외부 제조사 계정 발급·해지 규정** | 협력 제조사 회사 식별코드 배포 주체, 퇴사 담당자 계정 비활성화·승인 주기 확정 | 사내 관리자 승인 후 활성화 + 반기 1회 제조사 담당자 계정 일제 점검 및 만료 회수 | [ ] 확정 |
| 3. **사내 서버/DB 귀속 및 외부 폐기 일정** | 사내 Git, 서버(Docker/VM), 사내 PostgreSQL 17, S3/NAS 스토리지 할당 완료 목표일 확정 | 1Q 내 사내 환경 이관 완료 및 외부 테스트 환경(HF/Pages/Supabase) **즉시 폐기(Zero External Footprint)** | [ ] 확정 |
| 4. **`iText 5.5.13.3` AGPLv3 라이선스 해소** | 상용 라이선스 구매 vs 오픈소스 대체 라이브러리 교체 결정 | 1Q 사내 이관 작업 중 `PackagingSpecExportService.java`의 PDF 생성 엔진을 **OpenPDF(LGPL/MPL) 또는 Apache PDFBox(Apache-2.0)로 교체** | [ ] 확정 |

---

## 3. 파트 B — 사내 개발팀 기술 · 보안 검증표

### 3.1 아키텍처 · 웹 보안 · 유지보수성 · 품질 게이트 검증표

| 검증 영역 | 검증 항목 | 기술 구현 및 검증 결과 | 실제 코드 증빙 (`파일명:라인`) |
|---|---|---|---|
| **1. 아키텍처 & 배포 이식성** | 컨테이너·DB·프로파일 분리 | - **백엔드**: Spring Boot 3.4.13 (Java 17) 멀티스테이지 `Dockerfile`, 비루트 `qmsuser` 실행, `-Dspring.profiles.active=prod`<br>- **DB**: PostgreSQL 17 전용 최적화(`reWriteBatchedInserts=true`, `open-in-view=false`, Slow Query 300ms 감지) + **Flyway 168 SQL** 자동 스키마 생성<br>- **CI 실제 PG17 검증**: GitHub Actions에서 `postgres:17` 컨테이너에 Flyway 전체 마이그레이션 + `ddl-auto=validate` 통합 테스트 자동 검증 | - `Dockerfile:1-51`<br>- `application-prod.properties:3-68, 108-120`<br>- `.github/workflows/deploy.yml:41-83` |
| **2. 웹 보안 통제 (RBAC · 프록시 · XSS · RateLimit · CSRF)** | 동적 RBAC · 쿠키 · 입력 정제 · 폭주 방어 | - **동적 RBAC**: `CustomUserDetailsService`가 `Role.allowedMenus`·`allowedPermissions` JSON을 파싱해 `MENU_<KEY>_<ACTION>` 동적 권한 부여; `@EnableMethodSecurity` + 컨트롤러 `@PreAuthorize` 적용<br>- **동일 출처 프록시 & First-Party 쿠키**: `frontend/functions/**` → `lib/cfProxy.js`에서 `Set-Cookie`의 외부 `Domain=` 제거 후 `SameSite=Lax; Secure; HttpOnly; Path=/` 재작성 (사내 Nginx/Ingress 리버스 프록시로 그대로 치환 가능)<br>- **Origin/Referer CSRF 가드**: `PreflightBypassFilter`(`HIGHEST_PRECEDENCE`) 및 `SecurityConfig` `OncePerRequestFilter`에서 허용되지 않은 Cross-Origin 상태 변경(`POST/PUT/DELETE/PATCH`) 요청 **403 차단** + `CookieCsrfTokenRepository`<br>- **저장형 XSS 방어**: `XssSanitizer`가 Jsoup 화이트리스트(`RELAXED_SAFELIST`) / 태그 전면 제거(`Safelist.none()`) 제공<br>- **Rate Limiting**: `RateLimitFilter` (`Bucket4j` + `Caffeine`)로 `/api/vendor-upload/` 분당 10회, `/api/auth/verify-company` 분당 10회, `/api/auth/login` 분당 20회, 파일 업로드/메일 발송 분당 10회 제한 → 초과 시 **429 차단** | - `CustomUserDetailsService.java:60-100`<br>- `SecurityConfig.java:42-43, 66-111, 139-158, 279-298`<br>- `PreflightBypassFilter.java:35-46, 130-196`<br>- `frontend/lib/cfProxy.js:37-149`<br>- `frontend/functions/api/[[path]].js:1-17`<br>- `frontend/functions/uploads/[[path]].js:1-17`<br>- `XssSanitizer.java:16-53`<br>- `RateLimitFilter.java:42-49, 133-183` |
| **3. 유지보수성 & API 문서** | API 명세 · 코드베이스 맵 · 주석 표준화 | - **OpenAPI 3 / Swagger UI**: 6개 도메인 그룹(`00-전체-API` ~ `05-전자결재·동적화면·공통`) 제공 + `SecurityConfig`에서 `/swagger-ui/**`, `/v3/api-docs/**` **`hasRole("ADMIN")` 전용 보호**<br>- **표준 주석**: 백엔드 727개 Java 파일 및 프론트엔드 178개 JS/JSX 파일 주석 표준화 + `docs/CODEBASE_MAP.md`로 아키텍처·API 매핑 문서화 | - `SecurityConfig.java:146`<br>- `application-prod.properties:115-120`<br>- `docs/CODEBASE_MAP.md:1-63` |
| **4. 자동 품질 게이트 (CI & E2E)** | 빌드 · DDL · 보안감사 · 자동 E2E | - **백엔드**: `./mvnw test -Dspring.profiles.active=ci` (H2 DDL Validate 포함 `383` 테스트) + PostgreSQL 17 Flyway 실DB 검증<br>- **프론트엔드**: `npm audit --omit=dev` (취약점 0건), `npm run lint:undef` (`173` 파일 0위반), `npm run build` (`vite build`)<br>- **자동 E2E QA**: `npm run qa:local` (인증·격리, 전체 사이드바 메뉴 헬스체크, MDI 탭 유지, 모달/드롭다운 회귀 7개 자동 검증 → `qa-reports/qa_report_latest.md` 생성) | - `.github/workflows/deploy.yml:27-83`<br>- `frontend/package.json:6-13` |

### 3.2 사내 개발팀 이관 · 협업 체크리스트

| 순서 | 이관 단계 | 사내 개발팀 실행 항목 | 확인 기준 |
|:---:|---|---|---|
| 1 | **Git 저장소 이관** | 외부 Git 이력 미러링(`git push --mirror`) → 사내 GitLab/GitHub Enterprise 귀속 및 외부 리모트/HF Token 제거 | 외부 원격 저장소 접근 차단 확인 |
| 2 | **환경변수 & Secrets 이관** | `.env` / CI Secrets 재발급: `SPRING_DATASOURCE_*`, `APP_ENCRYPTION_SECRET_KEY`(16자+), `RESEND_API_KEY` (또는 사내 SMTP 전환), `STORAGE_S3_*` (또는 사내 NAS/MinIO), `CORS_ALLOWED_ORIGINS` (사내 도메인으로 변경) | `SecurityConfig.java` / `PreflightBypassFilter.java` 허용 도메인에 사내 도메인 등록 |
| 3 | **사내 PostgreSQL 17 & 파일 스토리지 연결** | 사내 PG17 DB 생성 후 기동 시 Flyway 168 SQL 자동 실행 확인; `/app/uploads` 영구 볼륨(PVC/NAS) 또는 사내 MinIO 연결 + `app.init.seed-dummy-data=false` 확인 | 기동 로그 Flyway 168개 완료 + `StoredFile` 업로드/서빙(`401`/`200`/`304`) 확인 |
| 4 | **리버스 프록시 & CI/QA 파이프라인 이관** | Cloudflare Pages Functions(`/api`, `/uploads`, `/swagger-ui`, `/v3`) 역할을 사내 Nginx/Ingress 동일 출처 라우팅으로 이관 + 사내 CI 러너에 `mvnw test`, PG17 검증, `npm run qa:local` 등록 | 사내 도메인 HTTPS 접속 + `SameSite=Lax; HttpOnly; Secure` 쿠키 발급 + CI 전 항목 PASS 확인 |
| 5 | **법무/라이선스 보완 조치** | `backend/pom.xml:94-97`의 `itextpdf:5.5.13.3` (AGPLv3)을 `OpenPDF` 또는 `Apache PDFBox`로 교체 후 외부 테스트 환경 일괄 삭제 | 외부 URL 접속 불가 확인 + `pom.xml` 내 AGPL 의존성 0건 |
