# QMS / IMS 사내 개발·정보보안팀 이관 전 보안 및 위생 감사 보고서

- **기준 커밋**: `033af92f` (감사·위생 정리 후 후속 커밋 반영 예정)
- **대상 스택**: Spring Boot `3.4.13` (Java 17) + PostgreSQL 17 (CI: H2 PostgreSQL Mode) + React 18 / Vite 4 + Cloudflare Pages Functions
- **감사 성격**: 사내 개발팀·정보보안팀 코드 리뷰 및 이관 검토 전 저장소 위생·시크릿·디버그 격리·보안 통제·오픈소스 라이선스 전수 감사

---

## 1. 요약 (Executive Summary)

### 1.1 저장소 위생 및 보안 상태 종합
- **프로덕션 워킹 트리**: API 키(`re_`, `sk-`, `AKIA`, `ghp_`), 개인키(`BEGIN PRIVATE KEY`), DB 패스워드 하드코딩 **0건** 확인.
- **즉시 조치 완료 항목**:
  1. 잔존 개발 파일 삭제 (`backend/implementation_plan.md`, `backend/package-lock.json` 및 미추적 임시 로그·디버그 파일 16종).
  2. `.gitignore` 보강 (`*.p8`, `*.pem`, `*.key`, `*.p12`, `*.jks`, `rsa_key*`, `qa-reports/`) 및 기존 추적 중이던 `qa-reports/*.md` Git 추적 해제(`git rm --cached`, 로컬 파일 보존).
  3. 루트 [`.env.example`](../.env.example) 신규 생성 (백엔드/프론트엔드/Cloudflare Pages Functions 전체 환경변수 목록화, 플레이스홀더 적용).
  4. 디버그 전용 컨트롤러(`DebugController`, `InternalDebugController`)의 프로파일 제한을 `@Profile("!prod")` → **`@Profile({"dev", "local"})`**로 강화하여 `prod` 및 `ci` 프로파일에서 빈 등록 원천 차단.
  5. `PreflightBypassFilter`에 `@ConditionalOnProperty(name = "app.security.preflight-bypass.enabled", havingValue = "true", matchIfMissing = true)` 토글 추가 (현행 Hugging Face + Cloudflare Pages 라이브 호환 유지, 사내 이관 시 환경변수 1줄로 즉시 비활성화 가능).
  6. `ResendEmailSender.java:157` 주석 내 개인 이메일 예시를 `admin@example.com`으로 치환하고, [`README.md`](../README.md)·[`SECURITY.md`](../SECURITY.md)를 사내 공개 기준(프로토타입 고지, 이관 정책, 라이선스 주의사항)으로 정비.

### 1.2 사내 공개 전 사용자 직접 확인·조치 필요 사항 (필수 권고)
1. **과거 Git 커밋(`17135b0d`) 시크릿·개인정보 흔적 존재**:
   - 과거 커밋 `17135b0d`의 임시 파일(`backend/DecryptProdSmtpSettings.java`, `backend/QueryProdUsers.java`, `backend/TestQuery.java`)에 DB/SMTP 관련 문자열(`***MASKED***`)과 개인 이메일(`yj***@gmail.com`)이 기록된 이력이 확인되었습니다. 현재 워킹 트리에서는 삭제되었으나 Git 히스토리에는 남아 있습니다.
   - **권고 조치**:
     - ① 사내 저장소로 이관하기 전, 해당 커밋에 노출되었던 **운영 DB/SMTP/관리자 비밀번호 및 API 키 전체 로테이션(재발급)** 수행.
     - ② 사내 Git 서버(GitLab/GitHub Enterprise)에는 과거 이력을 제외한 **클린 스냅샷(Squash 또는 단일 초기 커밋)**으로 이관 권장.
2. **해소 완료 항목 (추가 조치 완료)**:
   - **백엔드 PDF 라이브러리 AGPLv3 해소**: `com.itextpdf:itextpdf:5.5.13.3` (AGPLv3)을 전면 제거하고 **`org.apache.pdfbox:pdfbox:3.0.4` (Apache-2.0)** + 내장 한글 폰트(`fonts/NanumGothic.ttf`, SIL OFL 1.1)로 교체를 완료했습니다.
   - **`prod` 프로파일 초기 관리자 비밀번호 Fail-Fast**: `prod` 프로파일에서 `ADMIN_INITIAL_PASSWORD` 미설정/약한 비밀번호(`admin`, `admin123`, `1234`, `password`, 8자 미만) 시 `IllegalStateException`으로 기동을 즉시 중단합니다.
   - **잔여 `/debug/` 경로명 정리**: `ClaimController` `/api/claims/debug/status` → **`/api/claims/stats/status`**로 변경 완료했습니다.

---

## 2. 시크릿 · 개인정보 · 프로토타입 주소 스캔 결과표

> **원칙**: 모든 민감 값·개인 이메일 원문은 마스킹 처리하였으며, Git 이력 강제 재작성(`git filter-repo` 등)은 수행하지 않았습니다.

### 2.1 워킹 트리 스캔 결과 (정리 후 기준)
| 점검 항목 | 검출 건수 | 조치 내역 / 비고 |
|---|---:|---|
| API 키 (`re_`, `sk-`, `AKIA`, `ghp_`) | **0건** | 오탐(`RiskAssessment`, `PRE_INSPECTION`, `RE_INSPECTION`) 제외 실제 키 0건 |
| 개인키 (`BEGIN ... PRIVATE KEY`) / `jdbc:password=` | **0건** | 모든 DB/API 시크릿은 `${...}` 환경변수 주입 |
| 개인 이메일 (`gmail.com` 등) | **0건** *(실사용)* | `ResendEmailSender.java:157` 주석 내 예시 주소(`admin@example.com`으로 치환 완료), 테스트 목(`te***@gmail.com`) 및 SMTP 안내 문자열(`smtp.gmail.com`)만 존재 |
| 프로토타입 도메인 (`hf.space`, `qms-test.kro.kr`, `pages.dev`) | **다수 (의도적 유지)** | 현재 Hugging Face + Cloudflare Pages 라이브 테스트 호환을 위해 유지 (`SecurityConfig.java:217-221`, `PreflightBypassFilter.java:41-43`, `application-prod.properties:29,32,94`, `frontend/src/api.jsx:93`, `frontend/lib/cfProxy.js:8`, `frontend/public/_redirects`). 사내 이관 시 환경변수 및 허용 목록 치환 대상 |
| 로컬 개발용 기본 관리자 fallback | **0건 (`prod` Fail-Fast)** | `SystemInitializationService.java:108-120,123,320` 및 `SystemStartupRunner.java:48`에서 `prod` 프로파일 시 미설정/약한 비밀번호(`admin`, `admin123`, `1234`, `password`, 8자 미만) 감지 시 `IllegalStateException`으로 기동 즉시 중단 (`local`/`dev`/`ci` 편의 fallback만 유지) |

### 2.2 과거 Git 이력(`git log --all -p`) 주요 검출 내역
| 구분 | 커밋 해시 | 파일 경로 | 패턴 유형 | 마스킹 내역 및 권고 조치 |
|---|---|---|---|---|
| 과거 커밋 | `17135b0d` | `backend/DecryptProdSmtpSettings.java` | 하드코딩 자격증명 | `String password = "***MASKED***";` — **현재 삭제됨. 해당 비밀번호 로테이션 및 이관 시 클린 스냅샷 권장** |
| 과거 커밋 | `17135b0d` | `backend/QueryProdUsers.java` | 하드코딩 자격증명 | `String password = "***MASKED***";` — **현재 삭제됨. 해당 DB 비밀번호 로테이션 권장** |
| 과거 커밋 | `17135b0d` | `backend/TestQuery.java` | 개인 이메일 | `To: yj***@gmail.com` — **현재 삭제됨** |
| 과거 커밋 | `11a6cf91` | `backend/src/main/java/com/example/ims/service/ResendEmailSender.java` | 개인 이메일(주석) | `yj***@gmail.com` 주석 — **현재 워킹 트리에서 `admin@example.com`으로 치환 완료** |
| 과거/현재 | `d5576532` 외 | `application*.properties`, `PreflightBypassFilter.java`, `api.jsx`, `cfProxy.js` | 프로토타입 도메인 | `*.hf.space`, `qms-test.kro.kr`, `*.pages.dev` — 라이브 테스트용 유지, 사내 이관 시 환경변수 치환 |

---

## 3. 저장소 위생 정리 내역

1. **삭제 파일**:
   - Git 추적 중이던 잔존 개발 파일: `backend/implementation_plan.md`, `backend/package-lock.json` (`git rm -f`)
   - 미추적 임시·로그·테스트 잔존 파일 16종: `backend/cookies.doc`, `backend/DbTest.java`, `backend/CheckProductImg.class`, `backend/compile_errors.txt`, `backend/fix.js`, `backend/fix_all.js`, `backend/test.js`, `backend/products.json`, `backend/response.json`, `backend/sources.txt`, `backend/task.md`, `backend/test_spec_output.xlsx`, `backend/backend.log`, `backend/server.log`, `backend/test_run.log`, `backend/test_run_utf8.log`
2. **`.gitignore` 보강 ([`.gitignore`](../.gitignore#L1-L92))**:
   - 추가된 차단 패턴: `*.p8`, `*.pem`, `*.key`, `*.p12`, `*.jks`, `rsa_key*`, `qa-reports/` (기존 `.env*`, `!.env.example`, `*.log`, `uploads/`, `playwright-report/`, `test-results/`, `.DS_Store`, `Thumbs.db` 유지).
3. **Git 추적 해제 (`git rm --cached`, 로컬 파일 보존)**:
   - `qa-reports/full_qa_and_improvement_plan.md`, `qa-reports/qa_report_latest.md`
4. **루트 [`.env.example`](../.env.example) 신규 생성**:
   - 서버/프로파일(`PORT`, `SPRING_PROFILES_ACTIVE`, `JAVA_OPTS`), DB(`SPRING_DATASOURCE_*`, `HIBERNATE_DDL_AUTO`, `HIKARI_*`, `SUPABASE_DATASOURCE_*`), 보안·토글(`ADMIN_INITIAL_PASSWORD`, `APP_ENCRYPTION_SECRET_KEY`, `SESSION_COOKIE_SECURE`, `CORS_ALLOWED_ORIGINS`, `APP_SECURITY_PREFLIGHT_BYPASS_ENABLED`, `APP_RATE_LIMIT_*`), 스토리지(`STORAGE_*`, `FILE_UPLOAD_DIR`), 메일(`RESEND_*`, `APP_MAIL_FROM`), 프론트·프록시(`VITE_API_BASE_URL`, `VITE_USE_SAME_ORIGIN_PROXY`, `VITE_DISABLE_SAME_ORIGIN_PROXY`, `VITE_HQ_COMPANY_NAME`, `BACKEND_ORIGIN`) 전체 문서화.

---

## 4. 디버그 엔드포인트 & 우회 필터 격리 현황

| 대상 컴포넌트 | 경로 / 역할 | 변경 전 | 변경 후 및 이관 가이드 |
|---|---|---|---|
| `DebugController` ([DebugController.java:35-36](../backend/src/main/java/com/example/ims/controller/DebugController.java#L35-L36)) | `/api/debug/**` (운영 DB·사양서 진단) | `@Profile("!prod")` + `ROLE_ADMIN` | **`@Profile({"dev", "local"})`** + `ROLE_ADMIN` — `prod` 및 `ci` 프로파일에서 컨트롤러 빈 자체가 등록되지 않음 (`SecurityConfig.java:139` `.hasRole("ADMIN")` 유지) |
| `InternalDebugController` ([InternalDebugController.java:36-37,84](../backend/src/main/java/com/example/ims/controller/InternalDebugController.java#L36-L37)) | `/api/internal/**` (`db-audit`, `force-repair`, `check-schema`, `session-check`) | `@Profile("!prod")` + `ROLE_ADMIN` | **`@Profile({"dev", "local"})`** + `ROLE_ADMIN` — `prod` 및 `ci` 프로파일에서 빈 미등록 원천 차단 |
| `ClaimController.getDebugStatus` ([ClaimController.java:152-154](../backend/src/main/java/com/example/ims/controller/ClaimController.java#L152-L154)) | `/api/claims/stats/status` (건수 통계) | `/api/claims/debug/status` (`ROLE_ADMIN`) | **`/api/claims/stats/status`**로 경로명 정리 및 `@PreAuthorize("hasRole('ADMIN')")` 유지 (`frontend/src/api.jsx:1340` 동시 반영) |
| `SystemSettingController` ([SystemSettingController.java:51](../backend/src/main/java/com/example/ims/controller/SystemSettingController.java#L51)) | `/api/admin/system/test-email` | 관리자 메일 발송 테스트 | 정상 관리자 기능(메일 설정 UI 테스트 발송), `SecurityConfig.java:150` `hasRole("ADMIN")` 보호 유지 |
| `PreflightBypassFilter` ([PreflightBypassFilter.java:36-37](../backend/src/main/java/com/example/ims/config/PreflightBypassFilter.java#L36-L37)) | 프록시 CORS Preflight / `_method` / `text/plain` 우회 필터 | 항상 활성 (`@Component`) | **`@ConditionalOnProperty(name = "app.security.preflight-bypass.enabled", havingValue = "true", matchIfMissing = true)`** 적용. 현재 HF/Pages 환경은 기본값으로 100% 호환되며, **사내 동일 도메인 이관 시 환경변수 `APP_SECURITY_PREFLIGHT_BYPASS_ENABLED=false` 1줄로 즉시 비활성화** 가능 |

---

## 5. 보안 통제 구현 증빙표 & 오픈소스 라이선스 점검표

### 5.1 핵심 보안 통제 구현 증빙
| 보안 통제 항목 | 판정 | 코드 증빙 (`파일:라인`) |
|---|:---:|---|
| **`/actuator/**` 최소 노출** | **PASS** | `application-prod.properties:70` (`exposure.include=health,info`), `SecurityConfig.java:144-145` (`/actuator/health`, `/actuator/info` 외 전부 `hasRole("ADMIN")`) |
| **`/swagger-ui/**`, `/v3/api-docs/**` 관리자 보호** | **PASS** | `SecurityConfig.java:146` (`.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").hasRole("ADMIN")`) |
| **`/uploads/**` 인증 필수 + Path Traversal + IDOR** | **PASS** | `FileServingController.java:67-90` 및 후속 인증·소속 제조사 격리·`../` 차단(`UserJourneySimulationTest.java:189` `4xx` 차단 검증) |
| **비로그인 제조사 목록 차단 & 회사코드 Rate Limit** | **PASS** | `ManufacturerController.java:43` (`@PreAuthorize("isAuthenticated()")`), `AuthController.java:66` (`/verify-company`), `RateLimitFilter.java:150` |
| **제조사 수평 격리(IDOR) & 암호화·XSS·로그 보존** | **PASS** | `EncryptionUtil.java:30,57` (AES-GCM 12바이트 IV 인증 암호화), `XssSanitizer.java:32` (허용 태그 화이트리스트), `AccessLogRetentionScheduler.java:38` (`@Scheduled` 보존기간 만료 로그 자동 파기) |
| **쿠키 보안 (`HttpOnly`/`Secure`/`SameSite`)** | **PASS** | `application-prod.properties:18-22` (`QMS_SESSION_V2`, `http-only=true`, `secure=true`), `frontend/lib/cfProxy.js:37-60` (First-Party `SameSite=Lax; Secure; HttpOnly; Path=/` 재작성) |
| **`prod` 초기 관리자 비밀번호 Fail-Fast** | **PASS** | `SystemInitializationService.java:108-120,123,320`, `SystemStartupRunner.java:48` (`prod` 프로파일에서 `ADMIN_INITIAL_PASSWORD` 누락/약한 값 시 `IllegalStateException` 즉시 중단, 원문 비노출) |
| **클레임 통계 엔드포인트 보호 (`/api/claims/stats/status`)** | **PASS** | `ClaimController.java:152-154` (`@GetMapping("/stats/status")`, `@PreAuthorize("hasRole(...ADMIN_NAME)")`), `frontend/src/api.jsx:1340` |

### 5.2 오픈소스 라이선스 및 취약점 점검
| 계층 | 점검 도구 / 대상 | GPL / AGPL / LGPL 검출 | 취약점 / 비고 |
|---|---|:---:|---|
| **Frontend** | `frontend/package.json` (`node_modules` 실스캔) + `npm audit --omit=dev` | **0건** (prod/dev 모두 0건) | 취약점 **0건** (`xlsx`/SheetJS 제거 완료, `exceljs`·Apache-2.0/MIT/BSD 계열 사용) |
| **Backend** | `backend/pom.xml` (`pom.xml:92-97`) + `./mvnw dependency:tree` | **0건** | **`com.itextpdf` (AGPLv3) 전면 제거 → `org.apache.pdfbox:pdfbox:3.0.4` (Apache-2.0) 교체 완료**, 내장 한글 폰트 `NanumGothic.ttf` (SIL OFL 1.1). Spring Boot·Apache POI·Tika·PDFBox·AWS S3 SDK·Springdoc·Bucket4j(Apache-2.0), PostgreSQL JDBC(BSD-2), H2(MPL-2.0/EPL-1.0), Lombok/Jsoup(MIT) 모두 상용·사내 활용 가능 |

---

## 6. 사내 이관 시 해소 예정 기술 부채 목록 (이관 권장 순서)

1. **[1순위] 시크릿 로테이션 & 클린 스냅샷 이관**: 과거 커밋(`17135b0d`) 노출 비밀번호/키 전면 재발급 후 히스토리 정제된 클린 스냅샷으로 사내 Git 이관.
2. **[2순위] 사내 동일 도메인/리버스 프록시 전환 & 우회 계층 제거**:
   - `APP_SECURITY_PREFLIGHT_BYPASS_ENABLED=false` 설정으로 `PreflightBypassFilter` 비활성화.
   - `SecurityConfig.java` / `application-prod.properties`의 `*.hf.space`, `qms-test.kro.kr`, `*.pages.dev` CORS 허용 목록을 사내 도메인으로 교체하고 `SameSite=Lax` 단일 출처 쿠키 적용.
3. **[3순위] 데이터베이스 이관 (PostgreSQL 17 / Snowflake)**:
   - H2(`ci`) ↔ PostgreSQL(`prod`) 환경 차이 정리, Flyway `out-of-order=true` / `validate-on-migrate=false`(`application-prod.properties:12-13`)를 사내 기준에 맞게 엄격 모드(`validate-on-migrate=true`, `out-of-order=false`)로 정규화.
   - 기동 시 레거시 보정·시딩(`SystemInitializationService`)을 별도 1회성 마이그레이션/운영 배치로 분리.
4. **[4순위] 스토리지 전환**:
   - 500MB 무료 DB 기반 `StoredFile` 바이너리 동기화를 사내 전용 오브젝트 스토리지(S3/NAS) 단일 경로로 전환.
   - *(해소 완료)* `com.itextpdf:itextpdf:5.5.13.3` (AGPLv3) → `org.apache.pdfbox:pdfbox:3.0.4` (Apache-2.0) 교체 완료.

---

## 7. 최종 검증 성적표

| 검증 항목 | 실행 명령 / 테스트 클래스 | 결과 | 상세 수치 |
|---|---|---:|---|
| **백엔드 전체 테스트 (`DDL Validate` 포함)** | `backend/` `./mvnw.cmd -B test` | **PASS** | 총 **389건** (통과 **382건**, 실패 **0건**, 오류 **0건**, 기존 `@Disabled` 스킵 **7건**) |
| **디버그 컨트롤러 빈 미등록 검증 (`prod`/`ci`)** | `DebugControllerProfileIsolationTest` | **PASS** | **2건 통과 / 0건 실패** (`prod`·`ci`에서 `DebugController`, `InternalDebugController` 빈 미등록 확인) |
| **`prod` `ADMIN_INITIAL_PASSWORD` Fail-Fast** | `AdminPasswordFailFastTest` | **PASS** | **3건 통과 / 0건 실패** (미설정/약한 비밀번호 시 `IllegalStateException`, `ci`/`local` 비차단 확인) |
| **Apache PDFBox 한글 PDF 생성 검증** | `PackagingSpecExportPdfBoxTest` | **PASS** | **1건 통과 / 0건 실패** (`%PDF-` 헤더, 파일 크기 > 0, `PDFTextStripper` 한글 추출 확인) |
| **의존성 라이선스(GPL/AGPL/LGPL)** | `./mvnw dependency:tree` (`com.itextpdf,org.apache.pdfbox`) | **PASS** | `itextpdf` **0건**, `org.apache.pdfbox:pdfbox:3.0.4` (`Apache-2.0`) 확인 |
| **프론트엔드 프로덕션 보안 취약점** | `frontend/` `npm audit --omit=dev` | **PASS** | **0 vulnerabilities** |
| **프론트엔드 정적 미정의 식별자 검사** | `frontend/` `npm run lint:undef` | **PASS** | **174개 파일 스캔, 0건 위반** |
| **프론트엔드 프로덕션 빌드** | `frontend/` `npm run build` | **PASS** | **34.71s 빌드 성공** |
