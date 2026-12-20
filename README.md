---
title: qms
emoji: 🚀
colorFrom: blue
colorTo: green
sdk: docker
app_port: 7860
---

# QMS / IMS (통합 품질·제조 협업 관리 시스템)

화장품·의료기기 품질관리(eQMS, ISO 13485 / ISO 22716 / 21 CFR Part 11), 입고품질(COA), 클레임·CAPA·NCR, 포장사양서·3D 적재 시뮬레이션, 전자결재 및 협력 제조사 협업 포털을 제공하는 풀스택 웹 애플리케이션입니다.

> **안내 (사내 검토용 프로토타입 고지)**
> 현재 공개된 저장소 및 데모 환경은 **가상 더미 데이터 기반의 검증용 프로토타입**입니다.
> 정식 사내 도입 시에는 사내 전용 인프라(Snowflake / 사내 PostgreSQL, 전용 오브젝트 스토리지, 사내 동일 도메인 리버스 프록시)로 이관하여 운영할 예정입니다.
> 환경변수 구성 예시는 루트의 [`.env.example`](.env.example), 보안·위생 감사 내역은 [`docs/SECURITY_HANDOFF_AUDIT.md`](docs/SECURITY_HANDOFF_AUDIT.md)를 참고하십시오.

## 기술 스택
- **Backend**: Java 17, Spring Boot 3.4.13, Spring Security 6, Spring Data JPA / Hibernate 6.6, Flyway, PostgreSQL 17 (CI: H2 PostgreSQL Mode)
- **Frontend**: React 18, Vite 4, AG-Grid v35, MUI, Three.js, Axios

## 로컬 실행 및 검증 명령어

### 1. 백엔드 실행 및 테스트 (`backend/`)
```bash
cd backend
# 로컬 H2/PostgreSQL 환경변수(.env) 기반 기동
./mvnw spring-boot:run

# 격리 CI 프로파일 전체 테스트 (DDL Validate 포함)
./mvnw test -Dspring.profiles.active=ci
```

### 2. 프론트엔드 실행 및 검증 (`frontend/`)
```bash
cd frontend
npm ci
npm run dev          # http://localhost:5173

# 보안·정적·빌드 검증
npm audit --omit=dev
npm run lint:undef
npm run build
```

## 보안 및 이관 정책 요약
- **인증·인가**: 세션 쿠키(`HttpOnly`, `Secure`, `SameSite`) + 역할 기반 접근 제어(RBAC, `@PreAuthorize`) + `ROLE_MANUFACTURER` 소속 제조사 수평 격리(IDOR 차단).
- **파일 서빙(`/uploads/**`)**: 비로그인 `401` 차단, `../` Path Traversal 차단, 제조사 타사 파일 접근 `403` 차단.
- **프록시 우회 토글**: 외부 호스팅 테스트용 `PreflightBypassFilter`는 사내 동일 도메인 이관 시 `APP_SECURITY_PREFLIGHT_BYPASS_ENABLED=false`로 즉시 비활성화할 수 있습니다.
- 상세 보안 정책은 [`SECURITY.md`](SECURITY.md)를 참고하십시오.
