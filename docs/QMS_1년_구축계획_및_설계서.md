# 통합 품질관리시스템(QMS/IMS) 1년 신규 구축 마스터플랜 · DB · 화면 설계서

> **문서 목적**: 본 문서는 현재 구축·운영 중인 QMS/IMS 시스템의 전 영역(기준정보 · 물류포장 · 입고품질 · 생산감리 · 클레임 · 전자결재 · 글로벌 규제 eQMS 21단계 · 다층 보안)을 **처음부터 1년(12개월) 프로젝트로 체계적으로 설계·구축한다는 가정하에** 수립한 **단계별 구축 계획, 데이터베이스 테이블 설계, 화면(UI/UX) 설계, 권한·보안 아키텍처** 종합 설계서입니다.

---

## 목차
1. [프로젝트 개요 및 추진 체계](#1-프로젝트-개요-및-추진-체계)
2. [1년(4분기) 단계별 구축 마스터플랜 (WBS & 마일스톤)](#2-1년4분기-단계별-구축-마스터플랜-wbs--마일스톤)
3. [데이터베이스(DB) 아키텍처 및 테이블 설계](#3-데이터베이스db-아키텍처-및-테이블-설계)
4. [화면(UI/UX) 표준 및 상세 화면 설계](#4-화면uiux-표준-및-상세-화면-설계)
5. [권한(RBAC) · 제조사 격리 · 5계층 보안 설계](#5-권한rbac--제조사-격리--5계층-보안-설계)
6. [인프라 · 테스트 전략 · 데이터 이관 및 오픈 기준](#6-인프라--테스트-전략--데이터-이관-및-오픈-기준)

---

## 1. 프로젝트 개요 및 추진 체계

### 1.1 추진 배경 및 목표
- **통합 단일 원장 구축**: 제품·포장재·물류 계산, 입고품질(COA), 생산감리, 클레임, 전자결재를 단일 시스템에 통합하여 수기·엑셀 기반 업무 단절 해소
- **외부 협력사(제조사) 안전 협업**: 제조사가 직접 감리 사진, COA 성적서, 클레임 대책서, 필수 서류를 업로드하되 **타사 데이터·파일·연락처 접근을 원천 격리(IDOR 차단)**
- **글로벌 규제(eQMS) 자동화**: ISO 13485:2016, ISO 22716(화장품 GMP), ISO 14971, FDA 21 CFR Part 11/820, GAMP 5 요건을 수동 문서가 아닌 **시스템 Hard-Gate(차단 가드)**로 강제
- **운영 유연성 확보**: 코드 재배포 없이 신규 화면·컬럼·메뉴·결재선을 구성할 수 있는 노코드 동적 빌더 내재화

### 1.2 권장 기술 스택
| 계층 | 선정 기술 | 선정 사유 |
| :--- | :--- | :--- |
| **Frontend** | React 18 + Vite 4 + MUI 7 + AG-Grid 35 + Recharts + Three.js | 엔터프라이즈 대용량 그리드, 3D 적재 시뮬레이션, MDI 멀티탭 상태 보존에 최적화 |
| **Backend** | Java 17 LTS + Spring Boot 3.4 + Spring Security + Spring Session JDBC | 강력한 트랜잭션/메서드 보안(`@PreAuthorize`), 분산 세션 영속화, 배치 처리(`JdbcTemplate`) |
| **Database** | PostgreSQL 17 (Prod / Supabase) + H2 (Local / CI) + Flyway | 엄격한 스키마 버전 마이그레이션(`168+` 스크립트), JSONB·인덱스·대용량 이력 확장성 |
| **Storage / Mail** | S3 호환 Object Storage + DB 자가복구 캐시 + Resend API | 컨테이너 휘발성 방어(Self-Healing Cache), Resend Batch/Keep-Alive 고속 메일 발송 |
| **Security / CI** | Bucket4j + Caffeine + Apache Tika + DOMPurify + GitHub Actions + Playwright | IP Rate Limit, MIME/XSS 방어, PR/Push 단위 자동 회귀 & 취약점 게이트 |

### 1.3 1년 구축 표준 조직 구성 (총 7.5 M/M 기준)
| 역할 | 인원 | 주요 책임 범위 |
| :--- | :---: | :--- |
| **PM / 품질 도메인 BA** | 1명 | 1년 일정·리스크 통제, ISO/식약처/FDA 규제 요구사항 정의, 현업 UAT 주관 |
| **테크 리드 / 백엔드 아키텍트** | 1명 | 보안·RBAC·세션·감사추적(Part 11) 코어 설계, Flyway 스키마 총괄, CI/CD 구축 |
| **백엔드 엔지니어** | 1.5명 | 기준정보·WMS/COA·감리·클레임·결재·eQMS 21단계 도메인 API/서비스·테스트 |
| **프론트엔드 리드 / UI·UX** | 1명 | MDI 멀티탭 프레임워크, 5대 UI 표준 컴포넌트, 동적 화면/결재선 빌더, 3D 계산기 |
| **프론트엔드 엔지니어** | 1.5명 | 67개 화면 및 최대화 모달(`96vw×92vh`), AG-Grid 커스텀 셀, Recharts 대시보드 |
| **QA / 보안 / CSV 담당** | 1명 | H2 통합/IDOR 회귀 테스트, Playwright E2E 자동화, GAMP 5 IQ/OQ/PQ 프로토콜 검증 |
| **인프라 / DBA (겸임)** | 0.5명 | PostgreSQL 튜닝/백업, Cloudflare/Docker 배포, S3 스토리지, 모니터링/알림 |

---

## 2. 1년(4분기) 단계별 구축 마스터플랜 (WBS & 마일스톤)

```mermaid
flowchart LR
    Q1["Q1 (M1~M3)\n기반·보안·기준정보\n(Alpha: 기준정보 오픈)"]
    Q2["Q2 (M4~M6)\n품질운영·포털·전자결재\n(Beta: 사내+제조사 파일럿)"]
    Q3["Q3 (M7~M9)\neQMS 코어(문서~NCR)\n(Release Candidate 1)"]
    Q4["Q4 (M10~M12)\nCAPA·회수·Part11·CSV\n(Go-Live 전사 정식 오픈)"]
    Q1 --> Q2 --> Q3 --> Q4
```

### 2.1 분기별 상세 구축 일정 (12개월 WBS)

| 분기 | 월차 | 핵심 WBS 작업 내역 | 산출물 및 게이트(Milestone) |
| :---: | :---: | :--- | :--- |
| **Q1**<br>기반 &<br>기준정보 | **M1** | · 요구사항 확정(URS) & DB/API/UI 표준 가이드 제정<br>· GitHub Actions CI + Flyway V1~V20 코어 스키마<br>· 인증/세션(JDBC)·Origin 가드·Rate Limit·파일 보안 프레임워크 | **M1.1**: 보안/인증 베이스라인 & CI 파이프라인 가동 |
| | **M2** | · 8개 역할(RBAC) & 동적 권한 엔진(`PermissionService`)<br>· MDI 멀티탭 셸 · 5대 표준 컴포넌트 · 전역 로딩바<br>· 브랜드 · 제조사 · 유통채널(스티커) · 성분 안전성 검토 | **M1.2**: 기준정보 API/화면 및 제조사 수평격리 테스트 통과 |
| | **M3** | · 제품코드 마스터(단품/기획세트/이력) & BOM 마스터<br>· 포장공정 템플릿 · 3개 국어 포장사양서(엑셀/PDF)<br>· 아웃박스(1,100×1,100) 3D & 포장공간비율 계산기 | **Milestone 1 (Alpha)**: 기준정보·포장 엔지니어링 완료 |
| **Q2**<br>핵심 품질<br>& 협업 | **M4** | · WMS 입고 연계 & 검사등급(엄격/보통/완화) 자동 판정<br>· 국/영문 COA 모던 업로드 · 성적서 일괄 요청(JdbcTemplate Batch)<br>· Resend Batch/Keep-Alive 메일 엔진 & 제조사 한정 자동완성 | **M2.1**: 입고품질·성적서 고속 발송 검증 |
| | **M5** | · 신제품 생산감리(6종 실사 · 채널 스티커 가이드 · WebP 압축)<br>· 제조사 정기 Audit 체크리스트 & 스코어카드<br>· 필수 품질서류 주기별 자동 독촉 & 비회원 토큰 포털 | **M2.2**: 외부 제조사 협업 포털 파일럿 가동 |
| | **M6** | · 클레임 6-Step 워크플로 · 타사 오발송 차단 · LOT PPM 분석<br>· 통합 전자결재(문서유형 · 결재선 빌더 · 7개 결재함)<br>· 동적 메뉴/화면 빌더(Notion형 메타 그리드) & 6종 대시보드 | **Milestone 2 (Beta)**: 핵심 품질/협업 전 모듈 사내 파일럿 오픈 |
| **Q3**<br>eQMS<br>코어 | **M7** | · 의료기기 마스터(UDI) · SOP 매뉴얼 & `RegulatoryManualBanner`<br>· 통제문서(DMS 6단계 개정) · 교육훈련 & 직무자격 매트릭스<br>· 불변 감사로그(SHA-256 해시) & 전 테이블 Soft Delete 검증 | **M3.1**: DMS·교육·감사로그 불변성 검증 |
| | **M8** | · 위험관리(ISO 14971 위해요인 3계층 · 5×5 FMEA 매트릭스)<br>· 의료기기 설계개발 & DHF(6단계 · 양방향 RTM · 게이트 심의)<br>· 변경관리(CCB 5분류 영향평가 · 효과성 평가) | **M3.2**: 설계개발·위험·변경관리 Hard-Gate 적용 |
| | **M9** | · 공급업체 적격성(ASL) & 품질협약(QAA) 관리<br>· 전공정 LOT 양방향 추적성(GS1 UDI · ERP/WMS 대사)<br>· 부적합(NCR) 5-Why/HOLD 격리 & 시장출하 차단 가드 | **Milestone 3 (eQMS Core)**: ISO 13485/22716 핵심 게이트 완료 |
| **Q4**<br>규제완결<br>& 오픈 | **M10** | · 고객불만/이상사례(WHO-UMC 6단계 · 식약처 15일 기한)<br>· CAPA(5대 결함 소스 연계 · Fishbone 6M · 유효성 종결 차단)<br>· 규제보고(MFDS/FDA/EU MDR) & 회수(Recall) 수량 100% 대사 가드 | **M4.1**: 시판후 안전성·회수 폐쇄루프(Closed-Loop) 완성 |
| | **M11** | · 설비/KOLAS 교정(FAIL 자동 격리)·PM · 청정실 모니터링<br>· 내부심사(독립성 가드)·경영검토(12대 입력/3대 출력)<br>· 공식 원본(DEC-01) & 전자서명(§11.200 2차 인증) · CSV(IQ/OQ/PQ) | **M4.2**: 21 CFR Part 11 & GAMP 5 Go-Live 승인 게이트 완료 |
| | **M12** | · 기존 엑셀/레거시 데이터 클렌징 & 프로덕션 데이터 이관<br>· 부하 테스트(동시접속 700명 목표) · 모의해킹(IDOR/XSS/RateLimit)<br>· 현업·제조사 UAT 교육 · 최종 3자 서명 Go-Live & 안정화 지원 | **Milestone 4 (Go-Live)**: 전사 운영 오픈 & 유지보수 전환 |

---

## 3. 데이터베이스(DB) 아키텍처 및 테이블 설계

### 3.1 공통 DB 설계 표준 (Cross-Cutting Schema Standards)
1. **명명 규칙**: 테이블은 복수형 `snake_case` (예: `coa_request_logs`), Java 엔티티는 단수형 `PascalCase`, 컬럼은 `snake_case`.
2. **감사·이력 기본 컬럼**: 모든 업무 테이블에 `id (BIGSERIAL PK)`, `created_at`, `updated_at`, `created_by`, `updated_by`, `is_deleted (BOOLEAN DEFAULT FALSE)`, `deleted_at`, `version (BIGINT)` 포함.
3. **논리 삭제 & 자동 필터**: 전 테이블 `@SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")`로 조회 격리, 물리 `DELETE` 전면 금지.
4. **고속 배치 처리 예외 규칙**: `GenerationType.IDENTITY` 테이블에 100건 이상 대량 적재 시(`coa_request_logs`, `audit_logs` 등) `JdbcTemplate.batchUpdate()` 청크(150건) 사용 필수.

### 3.2 핵심 도메인 ERD 구조도

```mermaid
erDiagram
    MANUFACTURERS ||--o{ USERS : employs
    USERS }o--|| ROLES : assigned_by_role_key
    BRANDS ||--o{ PRODUCTS : owns
    MANUFACTURERS ||--o{ PRODUCTS : manufactures
    PRODUCTS ||--o{ PACKAGING_SPECIFICATIONS : has_specs
    PRODUCTS ||--o{ WMS_INBOUND : receives
    WMS_INBOUND ||--o{ COA_REQUEST_LOGS : tracks_coa
    PRODUCTS ||--o{ PRODUCTION_AUDITS : inspected_by
    PRODUCTS ||--o{ CLAIMS : reported_in
    CLAIMS ||--o{ CAPA_RECORDS : triggers
    NCR_REPORTS ||--o{ CAPA_RECORDS : triggers
    USERS ||--o{ APPROVAL_DOCUMENTS : drafts
    APPROVAL_DOCUMENTS ||--o{ APPROVAL_STEP_INSTANCES : routes
    USERS ||--o{ ELECTRONIC_SIGNATURES : signs_part11
```

### 3.3 도메인별 핵심 테이블 명세 (8대 영역 주요 40개 테이블)

#### (1) 인증 · 권한 · 보안 · 시스템 관리
| 테이블명 | PK / 주요 FK | 핵심 컬럼 및 인덱스 | 역할 및 비즈니스 제약 |
| :--- | :--- | :--- | :--- |
| `users` | `id` / `manufacturer_id` | `username(UQ)`, `password(BCrypt)`, `name`, `company_name`, `department`, `position`, `role`, `enabled`, `failed_attempts`, `locked`, `email_verified`, `verification_token(IDX)` | 사내 사용자 및 제조사 계정 관리. 5회 실패 잠금 및 `manufacturer_id` 기반 수평 격리 |
| `roles` | `id` | `role_key(UQ)`, `role_name`, `allowed_menus(TEXT/JSON)`, `description` | `ROLE_ADMIN` 외 7종 역할별 `{menuKey: ["VIEW","EDIT","DELETE"]}` 권한 매핑 |
| `audit_logs` | `id` | `entity_name`, `entity_id`, `action`, `actor`, `before_json`, `after_json`, `integrity_hash(SHA-256)`, `created_at` | 동기 트랜잭션 불변 감사로그. 물리 삭제 불가(`V131`), SHA-256 해시 체인(`V132`) |
| `access_logs` | `id` | `username`, `ip_address`, `uri`, `menu_key`, `action_type`, `user_agent`, `created_at` | 사용자 로그인·화면 이동·조회/다운로드 감사 추적 |
| `stored_files` | `id` | `relative_path(UQ)`, `original_filename`, `content_type`, `file_size`, `s3_key`, `blob_data` | 컨테이너 재시작 시 디스크 유실 파일을 S3/DB에서 자동 복구(Self-Healing) |
| `system_settings` | `id` | `setting_key(UQ)`, `setting_value`, `category`, `updated_at` | Resend API Key, 발신주소, 검사등급 기준 등 운영 동적 설정 |
| `bug_reports` | `id` | `screen_name`, `error_category`, `severity`, `description`, `server_error`, `reporter_username`, `status` | 5xx 장애·렌더 크래시 자동 수집(비밀번호/토큰 마스킹 후 저장) |

#### (2) 기준정보 · 제품 · 포장 · 물류
| 테이블명 | PK / 주요 FK | 핵심 컬럼 및 인덱스 | 역할 및 비즈니스 제약 |
| :--- | :--- | :--- | :--- |
| `brands` | `id` | `name(UQ)`, `manager_name`, `active`, `is_deleted` | 브랜드 기준정보 원장 |
| `manufacturers` | `id` | `name(UQ)`, `category`, `manufacturer_code`, `contact_person`, `department`, `email`, `phone_number`, `is_deleted` | 위탁 제조사 마스터. 다중 담당자 이메일 분할 및 스코어카드 기준 |
| `sales_channels` | `id` | `channel_code(UQ)`, `name`, `description`, `active` | 올리브영/쿠팡/EU 등 유통채널 마스터 |
| `channel_sticker_images` | `id` / `sales_channel_id` | `sticker_name`, `image_url`, `guidance_note` | 채널별 필수 라벨/스티커 예시 이미지(생산감리 연동) |
| `products` | `id` / `brand_id`, `manufacturer_id` | `item_code(UQ,IDX)`, `product_name`, `product_type`, `is_master`, `dimensions_status`, `shelf_life_months`, `is_deleted` | 제품코드 마스터. 대표 마스터(`M`) 및 기획세트 구분 관리 |
| `product_history` | `id` / `product_id` | `changed_fields`, `previous_value`, `new_value`, `changed_by`, `changed_at` | 제품 규격/제조사 변경 이력(제조사 타사 접근 격리) |
| `packaging_components` | `id` | `component_code(UQ)`, `category_id`, `name`, `material`, `dimensions_mm`, `unit_price` | BOM 포장 부자재 원장 (다층 재질 `master_packaging_material_layers` 포함) |
| `packaging_specifications` | `id` / `product_id` | `spec_type(DOM/EXP/IMP)`, `revision_no`, `pallet_width(1100)`, `pallet_depth(1100)`, `box_count_per_pallet`, `snapshot_json` | 포장사양서 & 아주팔레트(1,100×1,100mm) 물류 제약 검증 원장 |
| `space_ratio_check_logs` | `id` / `product_id` | `item_code`, `packaging_ratio_pct`, `packaging_layers`, `judgment(PASS/WARN/FAIL)`, `checked_by` | 환경부 과대포장(포장공간비율) 검증 이력 로그 |
| `regulatory_ingredients` | `id` | `inci_name(IDX)`, `kr_name`, `country`, `max_limit_pct`, `prohibited`, `precaution_rule` | 국가별 금지/한도 성분 규제 DB & 전성분 스캔 기준 |

#### (3) 입고품질 · 성적서 · 생산감리 · 클레임
| 테이블명 | PK / 주요 FK | 핵심 컬럼 및 인덱스 | 역할 및 비즈니스 제약 |
| :--- | :--- | :--- | :--- |
| `wms_inbound` | `id` | `grn_number`, `inbound_date(IDX)`, `item_code`, `product_name`, `lot_number`, `quantity`, `manufacturer`, `overall_status`, `inspection_level`, `coa_file_url`, `coa_file_url_eng`, `coa_decision_date` | WMS 입고 원장. 6단계 상태 및 국/영문 COA 파일 경로, 검사등급 보관 |
| `coa_request_logs` | `id` / `inbound_id` | `grn_number`, `item_code`, `manufacturer(IDX)`, `recipient_email`, `requested_at(IDX)`, `status(IDX)`, `reminder_count`, `fulfilled_at`, `lead_time_hours` | 성적서 요청 및 리드타임 추적. `JdbcTemplate.batchUpdate` 고속 적재 |
| `production_audits` | `id` | `item_code(IDX)`, `manufacturer_name`, `production_date`, `container_images`, `box_images`, `load_images`, `inbox_images`, `outbox_images`, `pallet_images`, `status`, `rejection_reason`, `is_disclosed` | 신제품 6종 사진 감리 & 승인/반려·공개 여부 제어 |
| `manufacturer_audits` | `id` / `manufacturer_id` | `audit_date`, `auditor_name`, `total_score`, `grade`, `status` | 협력사 정기 품질감사 마스터 (항목별 결과 `manufacturer_audit_results`) |
| `document_requirements` | `id` / `manufacturer_id` | `doc_type`, `required_cycle`, `expiry_date`, `status`, `file_url`, `last_requested_at` | 협력사 필수 품질서류 주기 만료 및 자동 독촉 원장 |
| `claims` | `id` | `claim_number(UQ)`, `receipt_date`, `item_code`, `lot_number`, `manufacturer`, `occurrence_qty`, `quality_status`, `mfr_status`, `shared_with_manufacturer`, `is_critical_claim`, `mfr_root_cause_analysis`, `claim_photos` | 6-Step 클레임 원장. 품질팀/제조사 입력 분리 및 `sharedWithManufacturer` 격리 |
| `mail_dispatch_histories` | `id` | `domain_type`, `ref_id`, `recipient_email`, `subject`, `status`, `sent_at`, `replied_at`, `reminder_count` | 클레임·감리·공지 메일 발송 및 회신/독촉 추적 로그 |

#### (4) 전자결재 · 공지 · 알림 · 동적 빌더
| 테이블명 | PK / 주요 FK | 핵심 컬럼 및 인덱스 | 역할 및 비즈니스 제약 |
| :--- | :--- | :--- | :--- |
| `approval_doc_types` | `id` | `doc_type_code(UQ)`, `name`, `linked_module`, `is_active` | 전자결재 문서유형 정의 (클레임, 생산감리, 변경관리 등 연계) |
| `approval_templates` | `id` / `doc_type_id` | `template_name`, `is_default` | 결재선 표준 템플릿 (`approval_template_steps`로 다단계 결재자/합의자 정의) |
| `approval_documents` | `id` / `doc_type_id`, `drafter_id` | `doc_number(UQ)`, `title`, `content_json`, `ref_entity_id`, `status(PENDING/IN_PROGRESS/COMPLETED/REJECTED)`, `created_at` | 기안 문서 원장. `approval_step_instances`로 각 단계 결재자·승인시각·코멘트 기록 |
| `announcements` | `id` / `category_id` | `announcement_number(UQ)`, `title`, `content`, `target_type(ALL/CATEGORY/MANUFACTURER)`, `target_manufacturer`, `active` | 타겟형 사내/제조사 공지 원장 |
| `notifications` | `id` / `user_id` | `title`, `message`, `type`, `link_url`, `is_read`, `created_at` | 사용자별 인앱 실시간 알림 및 읽음 상태 |
| `dynamic_menu` | `id` / `parent_id` | `menu_key(UQ)`, `label`, `icon`, `route_key`, `sort_order`, `is_protected` | 사이드바 메뉴 계층 트리 & 순서 동적 관리 (`dynamic_menu_permission` 연계) |
| `dynamic_screen` | `id` | `screen_key(UQ)`, `title`, `entity_source`, `layout_config_json` | Notion형 메타 그리드 (`screen_grid_column`, `screen_search_field`, `screen_form_field` 포함) |

#### (5) 글로벌 규제 eQMS (21단계 전용 핵심 테이블)
| 테이블명 | 관련 규격 | 핵심 컬럼 | 내재화 가드 & 연계 |
| :--- | :--- | :--- | :--- |
| `medical_device_products` | ISO 13485 / MFDS | `item_code`, `udi_di`, `device_class(1~4)`, `license_no`, `intended_use` | 의료기기 품목허가·등급 분리 관리 |
| `controlled_documents` | ISO 13485 §4.2.4 | `doc_no(UQ)`, `version_major`, `version_minor`, `status(DRAFT~OBSOLETE)`, `effective_date` | 개정 승인 시 구버전 자동 `OBSOLETE` 대체 |
| `training_courses` / `training_records` | ISO 13485 §6.2 | `course_code`, `target_roles`, `score`, `effectiveness_verified`, `expiry_date` | 직무-작업자 자격 매트릭스 및 유효기간 관리 |
| `risk_assessments` / `risk_hazard_items` | ISO 14971:2019 | `hazard`, `hazardous_situation`, `harm`, `pre_s/p/rpn`, `post_s/p/rpn`, `acceptable` | 5×5 FMEA 대책 전·후 위험 감소 및 잔여위험 수용성 판정 |
| `design_projects` / `design_control_items` | 21 CFR 820.30 | `phase(1~6)`, `item_type(INPUT/OUTPUT/V_V)`, `trace_parent_id`, `gate_approved` | DHF & 양방향 RTM 추적성 매트릭스, 단계 게이트 |
| `change_requests` / `change_action_items` | ISO 13485 §7.3.9 | `change_no`, `category(5종)`, `impact_analysis`, `ccb_decision`, `effectiveness_status` | CCB 심의 및 4단계 효과성 검증 미완료 시 종결 차단 |
| `supplier_qualifications` / `quality_agreements` | ISO 13485 §7.4 | `manufacturer_id`, `asl_status`, `eval_score`, `qaa_signed_at`, `retention_until` | ASL 적격성 및 QAA 품질협약 법정보존 |
| `traceability_batches` / `traceability_links` | 21 CFR 820.65 | `batch_no`, `gs1_udi_barcode`, `parent_batch_id`, `child_batch_id`, `erp_sync_status` | 원료→완제품→출하 양방향 추적성 및 ERP 대사 |
| `ncr_reports` / `ncr_action_items` | ISO 13485 §8.3 | `ncr_no`, `inbound_id`, `lot_number`, `hold_status`, `five_why_json`, `disposition` | 부적합 격리(`HOLD`) LOT 시장출하 원천 차단 |
| `capa_records` / `capa_action_items` | 21 CFR 820.100 | `capa_no`, `source_type(NCR/CLAIM/AUDIT)`, `fishbone_6m_json`, `effectiveness_verified` | 근본원인·유효성 미검증 시 종결 불가(이중 가드) |
| `complaint_safety_evaluations` / `vigilance_reports` / `product_recalls` | 21 CFR 803 / 820.198 | `who_umc_causality`, `no_investigation_reason`, `report_due_date`, `shipped_qty`, `recovered_qty` | 법정 기한 자동산출 및 회수 수량 100% 대사 불일치 종결 차단 |
| `equipments` / `calibration_records` / `environmental_monitorings` | ISO 13485 §7.6 | `equip_no`, `cal_cycle_months`, `cal_result(PASS/FAIL)`, `out_of_service`, `grade(C/D)`, `cfu` | 교정 `FAIL` 시 즉시 `OUT_OF_SERVICE` 격리 & 소급 영향평가 |
| `internal_audits` / `audit_findings` / `management_reviews` | ISO 19011 / §5.6 | `audit_no`, `auditor_dept`, `auditee_dept`, `severity(CRITICAL/MAJOR)`, `capa_id`, `inputs_12_json` | 피심사=심사원 부서 차단, Critical/Major 지적 시 CAPA 의무 연계 |
| `electronic_signatures` / `official_record_policies` | 21 CFR Part 11 | `signer_username`, `meaning`, `record_type`, `record_id`, `sha256_hash`, `manifest_json` | `§11.200` 비밀번호 2차 재인증 + SHA-256 서명 무결성 |
| `csv_validation_projects` / `csv_test_protocols` | GAMP 5 | `gamp_category(4/5)`, `protocol_type(IQ/OQ/PQ)`, `execution_result`, `go_live_approved` | 미완료 프로토콜/Major 결함 시 Go-Live 차단 + 3자 전자서명 |

---

## 4. 화면(UI/UX) 표준 및 상세 화면 설계

### 4.1 전체 레이아웃 셸 및 상태 관리 구조

```
┌──────────────────────────────────────────────────────────────────────────────────┐
│ [전역 상단 Axios 3px LinearProgress]  (무음/폴링 제외 모든 API 조회 시 자동 표시)      │
├──────────────────┬───────────────────────────────────────────────────────────────┤
│ 좌측 사이드바       │ 상단 MDI 멀티탭 바 ([📊 대시보드] [📦 제품코드 마스터 ×] [📦 입고품질 ×])│
│ (240px Accordion) ├───────────────────────────────────────────────────────────────┤
│                  │                                                               │
│ · 관리자 전용 메뉴  │  활성 탭 영역 (.tab-page-wrapper.tab-active)                    │
│ · 즐겨찾기         │   ├── [Tier 1] 표준 헤더 카드 (제목 + 액션버튼 + 설명 + SOP 배너)   │
│ · 품질/협업 모니터링 │   ├── [Tier 2] KPI 요약 카드 그리드 (좌측 컬러 포인트 보더)       │
│ · 제품/포장 기준정보│   ├── [Tier 3] 검색 필터 카드 (1줄 핵심 + 상세접힘 + 초기화/조회) │
│ · eQMS 규제 21단계 │   └── [Tier 4] AG-Grid 본문 (flex:1, CommonLoadingView 2프레임) │
│ · 통합 전자결재    │                                                               │
│                  │  ※ 비활성 탭은 left:-99999px 오프스크린 유지 (행/필터/페이지 보존) │
└──────────────────┴───────────────────────────────────────────────────────────────┘
```

### 4.2 프론트엔드 5대 UI/UX 필수 표준 규격 (`QMS-AI-RULES.md`)
1. **CSS 시스템**: Tailwind 미설치 환경 준수 — 순수 인라인 `style`, MUI `sx`, `index.css` 공용 토큰만 사용 (미정의 클래스 0건 `lint:undef` 검증).
2. **표준 헤더 (3-Tier Header)**: `#FFFFFF`, `border-radius: 16px`, 좌측 제목 + 우측 액션(엑셀/새로고침/+신규등록), 중단 규제 정합 요약(13px `#64748b`), 하단 `RegulatoryManualBanner`.
3. **KPI 카드 그리드**: `grid-template-columns: repeat(auto-fit, minmax(180px, 1fr))` (성적서 이력은 데스크톱 4열 / 모바일 2×2), 좌측 4px 상태 컬러 보더.
4. **검색 필터 & 데이터 그리드**: AG-Grid `theme="legacy"`, `rowHeight={54}`, `headerHeight={48}`, 데스크톱 1366×768 기준 그리드 최소 높이 460~540px 확보, 로딩 시 `CommonLoadingView` + 2-프레임 `requestAnimationFrame` 페인트 완료 해제.
5. **표준 최대화 모달 (3-Section Modal)**: `96vw × 92vh` (메일 미리보기는 COA `1440px×92vh`, 감리/클레임 `1040px×88vh`), 고정 헤더 · 내부 스크롤 본문 · 고정 푸터(좌 `[취소]` / 우 `[저장/발송]`).

### 4.3 주요 화면 상세 설계 목록 (핵심 대표 12개 화면)
| 화면 코드 | 화면명 | 주요 UI 컴포넌트 & 인터랙션 설계 | 권한/보안 제어 |
| :--- | :--- | :--- | :--- |
| `SCR-001` | 시스템 종합 대시보드 | 긴급 공지 배너, 미확인 결재·감리·클레임 요약 카드, Recharts 추이 그래프, 원클릭 딥링크 카드 | 공지 타겟 필터링, 결재 배지는 결재 권한 보유자만 폴링 |
| `SCR-010` | 제품코드 마스터 | 다중 키워드 쉼표/공백 AND 검색, 채널 멀티 드롭다운, 마스터(M)/기획세트 토글, `ProductDrawer` + `[📐 비율 검증]` 버튼 | `ROLE_MANUFACTURER` 본인 배정 품목만 노출, `ROLE_USER` 읽기 전용 |
| `SCR-020` | 포장사양서 & 계산기 | 1,100×1,100 팔레트 입력 폼, Three.js 3D 적재 미리보기, 공간비율 판정 테이블, 3국어 엑셀/PDF 다운로드 | `ROLE_RESPONSIBLE_SALES` 동적 권한(`packagingTemplates`) 연동 |
| `SCR-030` | 입고 품질 관리 | 검사등급(엄격/보통/완화) 뱃지, 부적합 KPI 토글, `COA (국문/영문)` 점선 필 업로드 버튼(드래그앤드롭/보기/교체/삭제), `CoaRequestPreviewModal`(32:68 좌우 2단 + 제조사 자동완성) | 제조사 본인 입고건만 조회, 타사 이메일 입력 시 발송 차단 |
| `SCR-035` | 성적서 요청 이력 | 풀폭 화이트 헤더, 4열 KPI(요청수/회신율/대기수/평균 리드타임), 0건 시에도 `<thead>` 유지, 선택 건 독촉 발송 | `coaHistory` 권한 및 제조사 자사 이력 격리 |
| `SCR-040` | 신제품 생산감리 | 상태 탭(`미진행`/`검토필요`/`완료`/`전체`), `ProductionAuditDrawer`(6종 사진 + WebP 압축 + 아웃박스 채널 스티커 썸네일/확대 보기 + 알림 메일 1040px 모달) | 품질팀 승인/반려·공개 토글, 제조사 등록/재제출만 허용 |
| `SCR-050` | 클레임 조회/입력 | 6단계 진행 상태 배지, 치명(Critical)/고객회신 필터, `ClaimDrawer`(품질/제조사 입력 분리 + 임시저장 복구 배너 + LOT 역추적 모달 + 메일 미리보기) | `sharedWithManufacturer=true`인 건만 제조사 열람 가능 |
| `SCR-060` | 통합 전자결재함 | 7개 결재함 탭, 좌측 목록 + `ApprovalDetailDrawer`(문서 원문 딥링크, 결재선 진행 바, 승인/반려 처리) | `ROLE_MANUFACTURER` 메뉴 및 API 전면 차단(403) |
| `SCR-070` | eQMS 표준 화면군 (16종) | 3단 헤더 + SOP 배너 + 6대 KPI + 필터 + AG-Grid + 표준 4종 최대화 모달(등록/상세/FMEA·RTM·게이트/전자서명 재인증) | ISO/FDA 가드 백엔드 강제, Part 11 비밀번호 재확인 모달 |
| `SCR-080` | 동적 화면 & 메뉴 빌더 | Notion형 메타 그리드(`dynScreenProduct`, `dynScreenClaim`), 드래그/순서 편집 메뉴 트리, `보호됨`·`+ 하위 추가` 버튼 nowrap | `ROLE_ADMIN` 전용 |
| `SCR-090` | 사용자 및 역할 권한 관리 | 가입 승인/계정 잠금 해제/비밀번호 초기화, 역할별 메뉴·액션(`VIEW/CREATE/EDIT/DELETE`) 체크박스 매트릭스 | `ROLE_ADMIN` 전용, 저장 시 서버 권한 캐시 즉시 무효화 |
| `SCR-095` | 비회원 제조사 서류 포털 | 로그인 불필요 일회성 URL(`?token=...`), 제출 대상 서류 목록 확인 및 10MB PDF 드래그 업로드 | Rate Limit(분당 10회) + Tika MIME 검증 |

---

## 5. 권한(RBAC) · 제조사 격리 · 5계층 보안 설계

### 5.1 8개 표준 역할(Role) 및 직무 분리(SoD)
- **사내 관리자/품질**: `ROLE_ADMIN`(전체/시스템/Go-Live), `ROLE_QUALITY`(품질/eQMS 총괄), `ROLE_QUALITY_TEAM`(품질 실무), `ROLE_DEVICE`(의료기기 특화)
- **사내 영업/일반**: `ROLE_RESPONSIBLE_SALES`(동적 권한 ON/OFF 대상), `ROLE_SALES`(조회·포장·클레임 접수), `ROLE_USER`(읽기 전용)
- **외부 협력사**: `ROLE_MANUFACTURER` — 로그인 시부터 사내 결재·시스템 관리·타사 정보 일체 분리

### 5.2 다층 보안 통제 아키텍처
1. **네트워크/CORS/출처 무결성**: 중앙 CORS Whitelist + `Origin/Referer` 가드 필터(허용 외 상태 변경 403 차단) + 프록시 환경 `PreflightBypassFilter`
2. **인증 및 세션**: BCrypt 해시, Spring Session JDBC(`QMS_SESSION_V2`), `migrateSession()`, 최대 5세션 제한, 5회 실패 잠금, Part 11 `§11.200` 2차 비밀번호 전자서명
3. **API Rate Limit**: `RateLimitFilter`(Bucket4j + Caffeine IP+Category 키)로 로그인(20/분), 서류 포털(10/분), 업로드(10/분), 메일 발송(10/분) 과부하 및 브루트포스 방어
4. **수평 격리(IDOR) & 파일 보안**: 컨트롤러·서비스·`FileServingController` 전 계층에서 `ROLE_MANUFACTURER` 소속 회사 검증, `/uploads/**` 비인증 401 차단, Apache Tika MIME 검사, 10MB 제한, `nosniff`, 비이미지 `attachment` 다운로드 강제
5. **무결성·감사·PII 마스킹**: 전 테이블 Soft Delete, 동기 커밋 + SHA-256 불변 감사로그, 로그 내 `token/password/email/phone` 자동 마스킹, `npm audit 0건` CI 게이트

---

## 6. 인프라 · 테스트 전략 · 데이터 이관 및 오픈 기준

### 6.1 데이터 이관(Data Migration) 및 병행 운영 전략 (M11~M12)
1. **마스터 정제 (M11 1~2주)**: 기존 ERP/엑셀 제품코드, 제조사(사업자/이메일), BOM 단가·규격 중복 제거 및 매핑 테이블 확정.
2. **이행 리허설 (M11 3~4주)**: 스테이징 PostgreSQL에 Flyway 스키마 적용 → ETL 스크립트 적재 → 건수/해시/샘플 대사 100% 일치 확인.
3. **파일럿 & 컷오버 (M12)**: 2주간 기존 메일/엑셀 방식과 병행(Parallel Run) 후, GAMP 5 CSV IQ/OQ/PQ 100% 통과 + 3자 전자서명(`OPERATIONAL`) 완료 시 전면 전환.

### 6.2 3단계 자동화 테스트 피라미드 & Go-Live 완료 기준
- **Level 1 · 백엔드 단위/통합 (`mvnw test -Dspring.profiles.active=ci`)**: 370+ 케이스 (Hibernate DDL Validate, IDOR/RBAC 권한 격리, 125건 JDBC Batch 저장, 전자서명/가드 로직) **실패 0건**.
- **Level 2 · 프론트엔드 정적 보안/빌드**: `npm audit --omit=dev` **취약점 0건**, `lint:undef` **위반 0건**, `vite build` 번들 성공.
- **Level 3 · Playwright 실화면 E2E**: 1920×1080 / 1366×768 / 390×844 해상도별 콘솔 에러 0건, MDI 탭 왕복 데이터 유지, 모달 크기/오발송 차단, 그리드 가시 높이 확보 통과.
