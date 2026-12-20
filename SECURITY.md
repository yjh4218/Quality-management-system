# QMS / IMS 보안 및 의존성 관리 정책 (SECURITY.md)

본 문서는 QMS/IMS 시스템의 보안 통제 원칙, 인증·격리 정책, 의존성 관리 및 사내 인프라 이관 기준을 정의합니다.

---

## 1. 플랫폼 및 인증·접근 통제 정책

- **백엔드 프레임워크**: Spring Boot `3.4.13` / Java `17` / Spring Security `6`
- **세션 및 쿠키 보안**:
  - 운영 프로파일(`application-prod.properties`): `HttpOnly=true`, `Secure=true`, `SameSite=None` (외부 Cross-Origin 테스트용) / Cloudflare Pages 동일 도메인 프록시 경유 시 `SameSite=Lax; Secure; HttpOnly; Path=/`로 First-Party 재작성 (`frontend/lib/cfProxy.js`).
  - 사내 동일 도메인 이관 시 `SameSite=Lax` 단일 출처 쿠키 정책으로 전환하고, `PreflightBypassFilter`는 `APP_SECURITY_PREFLIGHT_BYPASS_ENABLED=false`로 비활성화합니다.
- **RBAC 및 수평 격리 (IDOR 방어)**:
  - 모든 쓰기(`POST`/`PUT`/`DELETE`) 및 관리자 API는 `@PreAuthorize`로 역할별 통제하며, `ROLE_USER` 쓰기 차단 및 `ROLE_RESPONSIBLE_SALES` 동적 권한 제어를 적용합니다.
  - `ROLE_MANUFACTURER` 계정은 품목·포장사양서·생산감리·클레임·첨부파일 조회 시 본인 소속 회사 데이터만 접근할 수 있도록 서버 측에서 강제 격리합니다.
- **디버그·모니터링·API 문서 보호**:
  - `DebugController`, `InternalDebugController`는 `@Profile({"dev", "local"})`로 제한하여 `prod`/`ci` 환경에서 빈 등록을 원천 차단합니다.
  - `/actuator/**`는 `health`, `info` 외 전체 `ROLE_ADMIN` 전용으로 제한합니다.
  - `/swagger-ui/**`, `/v3/api-docs/**`는 `ROLE_ADMIN` 인증 시에만 접근을 허용합니다.
- **파일 서빙 및 업로드 보안**:
  - `/uploads/**`는 비로그인 요청 `401` 차단, `../` Path Traversal 차단, `ROLE_MANUFACTURER` 타사 파일 `403` 차단, `X-Content-Type-Options: nosniff` 및 비이미지 `Content-Disposition: attachment`를 강제합니다.
  - 업로드 용량 제한(단일 10MB / 요청 15MB) 및 Apache Tika MIME·확장자 검증을 적용합니다.
- **Rate Limiting · 암호화 · XSS · 로그 보존**:
  - Caffeine/Bucket4j 기반 `RateLimitFilter`로 로그인·회사 코드 검증(`/api/auth/verify-company`)·업로드 브루트포스 방어.
  - `EncryptionUtil`(AES 암호화), `XssSanitizer`(입력 새니타이즈), `AccessLogRetentionScheduler`(보존 기간 만료 접근 로그 자동 파기).

---

## 2. 프론트엔드 · 백엔드 의존성 및 라이선스 관리 정책

### 2.1 프론트엔드 (`frontend/package.json`)
- 프로덕션 취약점(`npm audit --omit=dev`): **0건** 유지 (`xlsx`/SheetJS 제거 완료, `exceljs` 기반으로 전환).
- Tailwind CSS 미설치 프로젝트이므로 스타일은 `frontend/src/index.css`, MUI `sx`, 인라인 `style`만 사용합니다.
- 상용/사내 배포 주의 라이선스(GPL/AGPL/LGPL): 프로덕션 및 개발 의존성 **0건**.

### 2.2 백엔드 (`backend/pom.xml`)
- **상용/사내 배포 주의 라이선스(GPL/AGPL/LGPL)**: **0건** (`com.itextpdf:itextpdf:5.5.13.3` AGPLv3 제거 완료, `org.apache.pdfbox:pdfbox:3.0.4` Apache-2.0 및 OFL 1.1 내장 한글 폰트 `NanumGothic.ttf`로 교체 완료).
- 그 외 주요 라이브러리(Spring Boot, PostgreSQL JDBC BSD-2, Apache POI/Tika/PDFBox/AWS S3/Springdoc/Bucket4j Apache-2.0, Lombok/Jsoup MIT)는 사내 활용에 호환되는 퍼미시브 라이선스입니다.

---

## 3. 시크릿 관리 원칙
- 모든 DB 접속정보, API 키(`RESEND_API_KEY`), 암호화 키(`APP_ENCRYPTION_SECRET_KEY`), 초기 관리자 비밀번호(`ADMIN_INITIAL_PASSWORD`)는 환경변수로만 주입하며 코드·설정 파일에 하드코딩하지 않습니다.
- 로컬 구성 시 루트 [`.env.example`](.env.example)을 참고하여 `.env`를 작성하십시오 (`.env`는 `.gitignore`로 커밋 차단).
