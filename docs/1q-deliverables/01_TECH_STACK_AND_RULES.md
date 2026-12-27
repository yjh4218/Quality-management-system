# 01. 사용 기술 스택 & 개발·보안 규칙 정의서 (`1Q-L1`)

> **연계 4DX 선행지표**: **`1Q-L1`** (매주 1Q 설계·보안 산출물 2개 영역 문서화)  
> **기준 저장소**: Spring Boot `3.5.16`(목표 `4.2`) + Java `17` + PostgreSQL `17` + React `18.3.1` + Vite `6.4.6` + AG-Grid `35.1.0` + MUI `7.3.9`

---

## 1. 언어 · 프레임워크 · 핵심 의존성 명세

| 계층 | 기술 / 라이브러리 | 버전 | 용도 및 선정 근거 | 출처 |
|---|---|---:|---|---|
| **Backend Runtime** | Java / Spring Boot | `17` / `3.5.16` (목표 `4.2`) | LTS 기반 안정성, Virtual/Async 및 Spring Security 6 지원 | `backend/pom.xml:8, 30` |
| **DB & Migration** | PostgreSQL / Flyway / Spring Data JPA | `17` / Boot managed | Flyway SQL 마이그레이션(`db/migration`, `V2` 이후) 기반 무중단 DDL 관리 | `application-prod.properties:6-15` |
| **Auth & Session** | Spring Security + Spring Session JDBC | Boot managed | 쿠키(`QMS_SESSION_V2`) DB 영속 세션, 동시 세션 최대 5개 | `application-prod.properties:18-22`, `SecurityConfig.java:166-170` |
| **Security & RateLimit** | Bucket4j + Caffeine + Jsoup + Tika + AES-GCM | `7.6.0` / `1.16.1` / `2.9.1` | API 속도 제한(429), XSS 정제, MIME 검증, AES-GCM 암호화 | `backend/pom.xml:104-162` |
| **Doc / Export** | Apache POI / iTextPDF*(교체 권고)* | `5.2.3` / `5.5.13.3` | 포장사양서·품목·클레임 엑셀 입출력 및 PDF 출력 *(iText AGPLv3→OpenPDF/PDFBox 교체 대상)* | `backend/pom.xml:88-97` |
| **API Spec** | Springdoc OpenAPI UI | `2.8.5` | `/swagger-ui/index.html` 및 `/v3/api-docs/*` (`ROLE_ADMIN` 보호) | `backend/pom.xml:166-169`, `SecurityConfig.java:146` |
| **Frontend Core** | React / Vite / Axios / MUI / AG-Grid | `18.3.1` / `6.4.6` / `1.22.0` / `7.3.9` / `35.1.0` | MDI 다중 탭 워크스페이스, 대용량 그리드, 반응형 다이얼로그 | `frontend/package.json:14-30` |
| **3D / Chart / Sanitizer** | Three.js / Recharts / DOMPurify | `0.185.1` / `3.8.0` / `3.5.1` | 3D 적재 시뮬레이션, KPI 차트, 클라이언트 HTML 정제 | `frontend/package.json:23-29` |
| **QA & Automation** | Playwright (`@playwright/test`) | `1.65.1` *(devOnly)* | `qa:local` 로컬 전수 E2E + `qa:prod` 실운영 읽기 전용 스모크 | `frontend/package.json:10-12, 31-35` |

---

## 2. 시스템 아키텍처 구조도 (현행 외부 검증 → 1Q 사내 이관)

```text
+-----------------------+       HTTPS (Same-Origin)       +-----------------------------------+
|  사용자 브라우저       | -----------------------------> | 리버스 프록시 계층                 |
| (React 18 + AG-Grid)  |   /api/** , /uploads/**        | (현행: Cloudflare Pages Functions  |
| - api.jsx baseURL=''  |   /swagger-ui/** , /v3/**      |  사내이관: 사내 Nginx / Ingress)   |
+-----------------------+                                 | - Domain= 제거, SameSite=Lax      |
                                                          | - HttpOnly, Secure, Path=/ 재작성 |
                                                          +-----------------+-----------------+
                                                                            |
                                                                            v (HTTPS / Internal)
+---------------------------------------------------------------------------------------------+
|  Spring Boot 3.5.16 WAS (Dockerfile: eclipse-temurin:17-jre, non-root qmsuser, port 7860)   |
|  1) PreflightBypassFilter (HIGHEST_PRECEDENCE): Origin 검증 + POST _method/text/plain 복원  |
|  2) RateLimitFilter (HIGHEST_PRECEDENCE+1): Bucket4j IP+Category 429 차단                    |
|  3) SecurityConfig: Spring Session JDBC + Origin/Referer 가드 + 동적 RBAC(@perm.can)        |
|  4) Domain Controllers & Services & JdbcTemplate 배치 / FileStorageService                   |
+---------------+-----------------------------------+---------------------------------+-------+
                |                                   |                                 |
                v                                   v                                 v
+-------------------------------+   +-------------------------------+   +---------------------------+
| PostgreSQL 17 (Flyway SQL)    |   | File Storage (Self-Healing)   |   | Mail Dispatcher (Async)   |
| - 업무 데이터 + Spring Session|   | - 1차: /app/uploads 로컬 캐시 |   | - Resend REST/Batch API   |
| - stored_files (BYTEA 백업)   |   | - 2차: stored_files DB / S3   |   |   (사내 이관 시 SMTP 가능) |
+-------------------------------+   +-------------------------------+   +---------------------------+
```

---

## 3. 프론트엔드 · 백엔드 개발 표준 규칙

1. **Tailwind CSS 미사용 원칙 (필수)**:
   - 이 프로젝트에는 Tailwind CSS가 설치·컴파일되지 않습니다(`frontend/package.json` 참조).
   - 모든 UI 스타일은 **`frontend/src/index.css` 공용 클래스, MUI (`sx` / `Dialog` / `LinearProgress`), 또는 인라인 `style`**만 사용합니다(`max-w-*`, `bg-slate-*`, `flex-col` 등 미정의 Tailwind 유틸리티 클래스 사용 금지).
2. **MDI 다중 탭 상태 보존 규칙 (`App.jsx` · `tabStateStore.js` · `useGridTabRecovery.js`)**:
   - 열린 상단 MDI 탭은 닫기(`×`) 전까지 DOM에서 언마운트하지 않으며, 비활성 탭은 `inert` + `aria-hidden` + `.tab-hidden`으로 포커스/스크린리더 간섭만 차단합니다.
   - 조회 화면은 검색 조건·현재 페이지·조회 결과를 `tabStateStore`에 보존하고, 마운트 시 `savedState?.hasSearched`가 존재하면 서버를 재호출하지 않고 복원 데이터를 유지합니다.
   - 탭 재활성화 시 `useGridTabRecovery`가 AG-Grid `hideOverlay()` 및 `refreshCells({ force: true })`를 실행해 `No Rows To Show` 오표시를 방지합니다.
3. **2-프레임 로딩 해제 & 비활성 탭 로더 격리 (`useDataLoading.js` · `CommonLoadingView.jsx`)**:
   - API 응답 직후 그리드/차트 가공 중 화면 깜빡임을 방지하기 위해 `finishLoadingAfterPaint` (`requestAnimationFrame` 2중 호출) 뒤에 로딩을 해제합니다.
   - `CommonLoadingView` (`variant="page"`)는 `position: absolute; inset: 0;`을 사용해 백그라운드 비활성 탭이 활성 탭 위에 2중 로더를 띄우지 못하게 격리합니다.
4. **전 화면 조회 기간 정책 (`useDateRangePreset.jsx`)**:
   - 일반 업무 조회 화면(클레임·입고품질·변경관리·접근로그·버그리포트 등): 기본 **`DEFAULT_RANGE_MONTHS = 3` (최근 3개월)** + 빠른 프리셋(`전체 / 1개월 / 3개월 / 6개월 / 1년`).
   - 감사·이력성 화면: `AUDIT_RANGE_YEARS = 1` (최근 1년) 또는 마스터 화면은 기간 필터 미적용.
   - 프론트 날짜 생성 시 UTC 시차 왜곡을 막기 위해 `formatLocalDate()` 로컬 연/월/일 포맷을 사용합니다.
5. **PostgreSQL 17 `lower(bytea)` 회피 규칙**:
   - Hibernate 6.6 + PostgreSQL 17 조합에서 JPQL의 `LOWER(:nullableParam)` 또는 `LOWER(CONCAT('%', :param, '%'))`에 `null`이 바인딩되면 `ERROR: function lower(bytea) does not exist` 오류가 발생합니다.
   - **표준 규칙**: Service에서 `null` / blank가 아닌 경우 미리 `"%" + keyword.trim().toLowerCase() + "%"` 패턴을 만들어 전달하거나, JPQL에서 `CAST(:param AS string)`을 사용합니다.
6. **보안·CORS 불변 규칙 (`CLAUDE.md` & `SECURITY.md`)**:
   - `PreflightBypassFilter.java`와 `SecurityConfig.java`의 기존 프록시 프리플라이트 우회, `/uploads/**` 인증 필수, `ROLE_MANUFACTURER` IDOR 격리, `/swagger-ui/**` `ROLE_ADMIN` 전용 보호는 임의로 약화하거나 삭제할 수 없습니다.
7. **CI & 자동 QA 게이트 규칙 (`.github/workflows/deploy.yml`)**:
   - 백엔드: `./mvnw test -Dspring.profiles.active=ci` (H2 DDL Validate 포함 `383` 테스트) + 실제 `postgres:17` 컨테이너 기반 Flyway & 통합 테스트.
   - 프론트엔드: `npm audit --omit=dev` (`0` 취약점) → `npm run lint:undef` (`173` 파일 `0` 위반) → `npm run build` → `npm run qa:local` (Playwright 5개 스위트 전수 통과).
