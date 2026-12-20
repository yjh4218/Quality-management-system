# 02. DB 거버넌스 & COO Staff · 법무팀 검토서 (`1Q-L1`)

> **연계 4DX 선행지표**: **`1Q-L1`** (매주 1Q 설계·보안 산출물 2개 영역 문서화)  
> **상위 브리핑 연계**: [2027_QMS_SECURITY_LEGAL_BRIEFING.md](../2027_QMS_SECURITY_LEGAL_BRIEFING.md)  
> **목적**: 사내 DB 생성부터 Flyway 스키마 관리, 백업·복구, 개인정보 암호화, 보존주기 및 외부 환경 완전 폐기까지의 통제 기준을 확정하고 COO Staff·법무보안팀의 공식 검토 승인을 획득합니다.

---

## 1. 사내 PostgreSQL 17 DB 거버넌스 정책

| 거버넌스 영역 | 현행 구현 및 사내 적용 표준 | 코드/설정 증빙 | 비고 |
|---|---|---|---|
| **1. DB 엔진 및 스키마 관리** | 표준 **PostgreSQL 17** 기반, 애플리케이션 기동 시 Flyway가 `V2`~`V164` 총 **168개 SQL**을 순차 적용하며 JPA `ddl-auto=none`(운영) / `validate`(CI)로 스키마 임의 변경 차단 | `application-prod.properties:6-15`, `.github/workflows/deploy.yml:74-75` | 사내 DBA 사전 DDL 검토 가능 |
| **2. 계정 분리 (최소 권한)** | DDL 배포/마이그레이션 전용 계정(`flyway`)과 런타임 CRUD 전용 앱 계정 분리 권고; DB 접속 정보는 환경변수(`${SPRING_DATASOURCE_URL}`, `USERNAME`, `PASSWORD`)로만 주입 | `application-prod.properties:3-5` | 소스 내 평문 자격증명 0건 |
| **3. 더미 시딩 운영 차단** | 운영 프로파일(`prod`)에서 초기 더미 데이터 시딩 및 기동 시 레거시 스키마 보정을 명시적으로 비활성화 | `application-prod.properties:111-113` (`seed-dummy-data=false`, `repair-schema-on-startup=false`) | 운영 DB 오염 원천 차단 |
| **4. 소프트 삭제 & 복구 거버넌스** | 핵심 마스터·품질 데이터(`Product`, `Manufacturer`, `Claim`, `SalesChannel`, `Announcement`)에 `is_deleted` + `@SQLRestriction` 적용; 휴지통 복구·영구삭제는 `ROLE_ADMIN` 전용 | `Product.java:21`, `Claim.java:27, 43-54`, `SecurityConfig.java:151` | 오삭제 시 즉시 복구 가능 |
| **5. 백업 및 시점 복구(PITR)** | 사내 PostgreSQL 17 일 1회 `pg_dump` 전체 백업 + WAL 아카이빙(PITR) 권고; 첨부파일 바이너리는 DB(`stored_files`) 또는 사내 NAS/S3 버킷으로 이중 보존 | `StoredFile.java:20-44`, `FileStorageService.java:32-39` | 컨테이너 재기동 시 자가복구 지원 |
| **6. 오픈소스 라이선스 컴플라이언스** | 프론트엔드 15개 패키지 전부 `MIT` / `MPL-2.0 or Apache-2.0`; **백엔드 `com.itextpdf:itextpdf:5.5.13.3` (`AGPLv3`)** 1건은 사내 이관 전 OpenPDF(LGPL/MPL) 또는 Apache PDFBox(Apache-2.0)로 교체 | `backend/pom.xml:94-97`, `PackagingSpecExportService.java:11-20` | 1Q 사내 이관 필수 조치 항목 |

---

## 2. 개인정보 보호 · 암호화 · 보존주기 통제표

| 통제 항목 | 적용 대상 | 구현 메커니즘 | 증빙 (`파일명:라인`) | 사내 확정 필요 사항 |
|---|---|---|---|---|
| **비밀번호 단방향 해싱** | `users.password` | `BCryptPasswordEncoder` 해싱 + 영문·숫자·특수문자 포함 8~64자 복잡도 검증 | `SecurityConfig.java:252-255`, `AuthService.java:174, 486-496` | 현행 유지 |
| **로그인 실패 잠금 & DoS 방어** | 사용자 계정 & 접속 IP | 계정 5회 연속 실패 시 `locked=true` 잠금 (`admin` 제외), IP당 15분 캐시 임계치 초과 시 `429` 차단 | `CustomAuthenticationFailureHandler.java:49-109` | 잠금 해제 절차 확정 |
| **민감 정보 양방향 암호화** | 암호화 대상 컬럼 | `AES/GCM/NoPadding` (128비트 인증 태그 + 매 회 `SecureRandom` 12B IV), 비밀키 16자 미만 시 기동 차단 | `EncryptionUtil.java:30-80, 140-145` | 사내 KMS/Vault 키 관리 |
| **트래픽 접속 로그 보존주기** | `access_logs`, 페이지 이동 로그 | `AccessLogRetentionScheduler` 매일 새벽 03:30 실행, 기본 **`90일`** 경과 데이터 자동 정리 (`app.log.retention-days`) | `AccessLogRetentionScheduler.java:29-56`, `AccessLog.java:18-46` | 사내 개인정보 처리방침(예: 90일 vs 6개월) 확정 |
| **불변 감사 추적 & 공식 기록** | `audit_logs`, 전자서명 | `AuditLog`에 `SHA-256` 해시(`record_hash`) 기록 및 영구 불변 보존; 21 CFR Part 11 비밀번호 2차 재인증 서명 | `AuditLog.java:66-100`, `OfficialRecordPolicyService.java:73-91` | GMP/ISO 13485 10년+ 보존 확정 |
| **세션 타임아웃 & 동시 접속** | `QMS_SESSION_V2` | `HttpOnly; Secure; SameSite=Lax`(프록시 경유), 타임아웃 `30분`, 동시 세션 최대 `5개`, `migrateSession()` | `application-prod.properties:18-22`, `SecurityConfig.java:166-170` | 30분 / 동시접속 수 적정성 확인 |

---

## 3. 외부 → 사내 100% 이관 & 폐기 체크리스트 (Zero External Footprint)

| 단계 | 이관/검증 항목 | 실행 책임 | 완료 기준 | 상태 |
|:---:|---|---|---|:---:|
| 1 | 외부 프로토타입에 고객·거래처 실데이터 미적재 확인 (`seed-dummy-data` 가상 데이터 한정) | PM / 보안담당 | 외부 DB 스냅샷 실데이터 0건 확인 | [ ] |
| 2 | 소스코드 사내 Git 저장소(`git push --mirror`) 귀속 및 외부 리모트/HF Token 폐기 | 사내 개발팀 | 사내 Git 단독 소스 관리 전환 | [ ] |
| 3 | 사내 PostgreSQL 17 DB 생성 + `Flyway` 168 SQL 초기 구축 + app 전용 계정 분리 | 사내 DBA / 개발팀 | `flyway_schema_history` 168건 정상 | [ ] |
| 4 | 사내 파일 스토리지(NAS PVC 또는 사내 MinIO/S3) 연결 및 `/uploads/**` `401`/`403` 검증 | 사내 인프라팀 | 비로그인 401, 타 제조사 403 실측 | [ ] |
| 5 | `pom.xml` `itextpdf:5.5.13.3` (AGPLv3) → `OpenPDF` 또는 `Apache PDFBox` 교체 완료 | PM / 개발팀 | AGPL 의존성 0건 & PDF 출력 정상 | [ ] |
| 6 | 사내 Nginx/Ingress 동일 도메인 프록시 전환 (`Set-Cookie` First-Party 재작성) | 사내 인프라팀 | 크롬 시크릿 창 로그인 & F5 유지 | [ ] |
| 7 | 외부 검증 환경(`hf.space`, `pages.dev`, `qms-test.kro.kr`, 외부 Supabase DB/키) 완전 삭제 | PM / COO Staff | 외부 URL 404/접속 불가 및 키 폐기 | [ ] |

---

## 4. COO Staff · 법무보안팀 검토 승인 서명표

| 검토 부서 / 직책 | 주요 검토 및 의결 사항 | 의결 결과 | 검토자 / 일자 | 서명 |
|---|---|---|---|---|
| **법무보안팀** | 1) 트래픽 로그 보관 연한(`90일` vs 사내 규정)<br>2) `iTextPDF` AGPLv3 교체 방안 적정성<br>3) 외부 제조사 계정 발급·해지·IDOR 격리 정책 | [ ] 승인 / [ ] 조건부 승인 | `          ` / `2027-  -  ` | |
| **사내 개발팀** | 1) Docker + PostgreSQL 17 + Flyway 이식성<br>2) 사내 Git·CI·스토리지·리버스 프록시 연동 일정 | [ ] 승인 / [ ] 조건부 승인 | `          ` / `2027-  -  ` | |
| **COO Staff (스폰서)** | 1) 1Q 내 Zero External Footprint 전환 승인<br>2) 2027년 1Q~3Q 4DX WIG/선행지표 및 주간 20분 책무 회의 착수 | [ ] 최종 승인 | `          ` / `2027-  -  ` | |
