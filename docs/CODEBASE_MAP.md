# QMS/IMS 코드베이스 아키텍처 맵 & API 문서 안내

> **대상 커밋 기준**: `2d04443` 이후 (Spring Boot 3.4.13 + Java 17 + PostgreSQL 17 + React + Vite + AG-Grid + MUI + Cloudflare Pages)  
> **문서 목적**: 신규 개발자 및 외부 유지보수 담당자가 백엔드 패키지 구조, 68개 REST 컨트롤러, 프론트엔드 화면/컴포넌트/API 연결 관계, 영구 자동 QA 체계(`qa:local` / `qa:prod`), 그리고 외부 접속용 Swagger UI 사용 절차를 즉시 파악할 수 있도록 정리한 기준 문서입니다.  
> **주석 표준화 완료**: 백엔드 전 계층(`config`/`controller`/`service`/`repository`/`entity`/`dto` 등 100%) 및 프론트엔드 전 계층(`functions`/`lib`/`pages`/`modals`/`drawers`/`components`/`hooks`/`utils` 100%) 한국어 Javadoc/JSDoc 및 내부 `//` 로직 주석 표준화 완료.

---

## 1. 외부 접속용 OpenAPI 3 / Swagger UI 안내

### 1.1 접속 URL 및 명세 엔드포인트
- **Swagger UI 브라우저 접속 URL**: `/swagger-ui/index.html` (예: 운영 서버 `https://<도메인>/swagger-ui/index.html`, 로컬 `http://localhost:8080/swagger-ui/index.html`)
- **OpenAPI 3 JSON 명세**:
  - 전체 API 통합: `/v3/api-docs/00-전체-API`
  - 도메인 그룹별 JSON: `/v3/api-docs/{group-name}`
- **운영 환경 설정** (`backend/src/main/resources/application-prod.properties`):
  - `springdoc.swagger-ui.enabled=true`
  - `springdoc.api-docs.enabled=true`
  - `springdoc.swagger-ui.tags-sorter=alpha`
  - `springdoc.swagger-ui.operations-sorter=method`

### 1.2 OpenAPI 도메인 그룹 (`OpenApiConfig.java`)
`OpenApiConfig`에서 모든 API 엔드포인트를 업무 도메인별 6개 그룹(`GroupedOpenApi`)으로 분리 제공합니다.

| 그룹명 (`Select a definition`) | 포함 경로 패턴 | 주요 업무 영역 |
|---|---|---|
| `00-전체-API` | `/api/**`, `/uploads/**`, `/` | 시스템 전체 엔드포인트 통합 조회 |
| `01-인증·관리자` | `/api/auth/**`, `/api/admin/users/**`, `/api/admin/roles/**`, `/api/admin/logs/**`, `/api/admin/system/**`, `/api/admin/trash/**`, `/api/logs/**`, `/api/bug-reports/**`, `/api/system-settings/**`, `/api/guides/**`, `/api/debug/**`, `/api/internal/**` | 로그인/세션/비밀번호 재설정, 사용자/권한/로그/휴지통, 버그리포트, 시스템·메일 설정, 가이드 |
| `02-품목·포장사양` | `/api/products/**`, `/api/brands/**`, `/api/manufacturers/**`, `/api/manufacturer-categories/**`, `/api/packaging-specs/**`, `/api/space-ratio/**`, `/api/admin/bom-categories/**`, `/api/admin/master-data/**`, `/api/channel-note-categories/**`, `/api/sales-channels/**`, `/api/quality/ingredients/**`, `/api/compliance/**`, `/api/medical-devices/**` | 제품코드 마스터, 포장사양서/공간비율/BOM/공통스펙, 유통채널, 전성분 규제, 의료기기 마스터 |
| `03-입고품질·생산감리` | `/api/quality/*`, `/api/quality/inbound/**`, `/api/quality/request-coa/**`, `/api/quality/coa-requests/**`, `/api/quality/non-conforming-stats`, `/api/quality-reports/**`, `/api/quality-analytics/**`, `/api/quality/suppliers/**`, `/api/production-audits/**`, `/api/manufacturer-audits/**`, `/api/audit-templates/**`, `/api/document-requests/**`, `/api/vendor-upload/**`, `/uploads/**` | WMS 입고품질, COA 일괄 발송/회신 이력, 생산/제조사 감리, 협력사 필수서류, 비회원 업로드, 보안 파일 서빙 |
| `04-클레임·NCR·CAPA·감사` | `/api/claims/**`, `/api/complaints/**`, `/api/capa/**`, `/api/ncr/**`, `/api/controlled-documents/**`, `/api/training/**`, `/api/traceability/**`, `/api/internal-audits/**`, `/api/facilities/**`, `/api/quality/risks/**`, `/api/quality/design-controls/**`, `/api/quality/change-controls/**`, `/api/vigilance-recall/**`, `/api/vigilance/**`, `/api/recalls/**`, `/api/official-records/**`, `/api/csv-validation/**` | 고객 클레임/PPM 분석, 안전성 평가, NCR, CAPA, ISO 13485/9001/GMP eQMS 모듈, 21 CFR Part 11 전자서명 & CSV |
| `05-전자결재·동적화면·공통` | `/api/approvals/**`, `/api/approval-doc-types/**`, `/api/approval-templates/**`, `/api/admin/approval-doc-types/**`, `/api/admin/approval-templates/**`, `/api/admin/notification-rules/**`, `/api/departments/**`, `/api/admin/departments/**`, `/api/announcements/**`, `/api/notifications/**`, `/api/mail-categories/**`, `/api/mail-histories/**`, `/api/mail-templates/**`, `/api/dashboard/**`, `/api/dashboard-layouts/**`, `/api/dynamic/**`, `/` | 전자결재 기안/결재/템플릿/문서유형, 부서, 공지/알림/메일 이력, 정적·노코드 동적 대시보드 및 동적 메뉴·화면 |

### 1.3 보안 보호 및 관리자 로그인 절차
- **접근 통제 정책 (`SecurityConfig.java`)**:
  - `.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").hasRole("ADMIN")`
  - 비로그인 익명 요청은 `401 Unauthorized`, 일반 사내 사용자(`ROLE_USER`) 및 제조사 계정(`ROLE_MANUFACTURER`)은 `403 Forbidden`으로 차단되며, `ROLE_ADMIN` 인증 시에만 `200 OK`가 허용됩니다.
  - `apiDocs` (`ApiDocsPage.jsx`) 메뉴를 통해 관리자(`ROLE_ADMIN`) UI 내에서 Swagger UI 링크, 전체/도메인 그룹 OpenAPI JSON 링크 및 인앱 명세 탐색기를 바로 확인할 수 있습니다.
- **외부 브라우저 접속 및 `Try it out` 실행 절차**:
  1. 먼저 메인 웹 로그인 화면(`/`)에서 **`ROLE_ADMIN` 계정**으로 로그인합니다. (`POST /api/auth/login` 성공 시 Spring Session JDBC 인증 쿠키 **`QMS_SESSION_V2`**가 브라우저에 저장됩니다.)
  2. 동일 브라우저 세션의 새 탭에서 **`https://<도메인>/swagger-ui/index.html`** 로 이동합니다.
  3. 상단 `Select a definition` 드롭다운에서 원하는 도메인 그룹(예: `03-입고품질·생산감리`)을 선택합니다.
  4. 상태 변경(`POST`/`PUT`/`PATCH`/`DELETE`) 엔드포인트 테스트 시에는 동일 오리진(`/swagger-ui/index.html`)에서 실행되어야 `SecurityConfig`의 `Origin`/`Referer` 가드를 통과하며, `X-XSRF-TOKEN` 쿠키 기반 정책에 맞게 세션이 유지됩니다.
  5. 운영 DB 변경이 수반되는 `POST`/`PUT`/`DELETE` 호출은 가급적 스테이징/격리 환경(`--spring.profiles.active=ci`) 또는 조회성(`GET`) 위주로 검증하십시오.

---

## 2. 백엔드 아키텍처 맵 (`backend/src/main/java/com/example/ims/`)

### 2.1 패키지별 역할 및 핵심 파일 요약표

| 패키지 | 파일 수 | 주요 역할 | 핵심 파일 (샘플) |
|---|---:|---|---|
| `config` | 17 | 보안(RBAC/CORS/CSRF), 세션(JDBC), 프록시 프리플라이트 복원, OpenAPI, 캐시, 비동기 메일 스레드풀, 초기 데이터 시딩 | `SecurityConfig.java`, `PreflightBypassFilter.java`, `RateLimitFilter.java`, `OpenApiConfig.java`, `SessionConfig.java`, `WebConfig.java`, `AsyncConfig.java`, `CacheConfig.java`, `DatabaseSeeder.java`, `PerformanceLoggingFilter.java`, `RoleConstants.java`, `StorageConfig.java` |
| `controller` | 68 | HTTP 요청 수신, 입력 DTO `@Valid` 검증, `@PreAuthorize` 권한 검사, 제조사 수평 격리(IDOR 차단), `@Tag`/`@Operation` OpenAPI 명세 | `AuthController.java`, `ProductController.java`, `QualityReportController.java`, `ProductionAuditController.java`, `ClaimController.java`, `ApprovalController.java`, `FileServingController.java`, `DynamicScreenController.java` 등 68개 전수 문서화 완료 |
| `service` | 84 | `@Transactional` 트랜잭션 경계, 비즈니스 규칙/상태 전이, 메일(Resend/SMTP)·WMS·S3/로컬 파일 연동, JDBC 배치 저장 (`service/packaging/spaceratio/` 전략 패턴 포함) | `AuthService.java`, `ProductService.java`, `QualityReportService.java`, `PackagingSpecService.java`, `SpaceRatioService.java`, `ProductionAuditService.java`, `ClaimService.java`, `ApprovalService.java`, `ResendEmailSender.java`, `FileStorageService.java`, `SystemInitializationService.java`, `DocumentRequestService.java` |
| `entity` | 241 | JPA 엔티티 및 도메인 열거형(Enum) — 감사 추적, 전자서명, 21 CFR Part 11/ISO 13485 eQMS 모델, 동적 화면 스키마 | `User.java`, `Role.java`, `Product.java`, `WmsInbound.java`, `CoaRequestLog.java`, `PackagingSpecification.java`, `ProductionAudit.java`, `Claim.java`, `ApprovalDocument.java`, `CapaRecord.java`, `NonConformanceReport.java`, `StoredFile.java`, `DynamicScreen.java` |
| `repository` | 126 | Spring Data JPA 인터페이스(125개) 및 동적 Querydsl/Specification (`DocumentRequirementSpecification.java`) | `UserRepository.java`, `ProductRepository.java`, `WmsInboundRepository.java`, `CoaRequestLogRepository.java`, `ManufacturerRepository.java`, `ApprovalDocumentRepository.java`, `StoredFileRepository.java` |
| `dto` | 171 | Request/Response 불변 Record 및 DTO (`ApiResponse<T>` 공통 래퍼 + `dto/dynamic/` 9개 포함) | `ApiResponse.java`, `UserRecipientDto.java`, `ProductSummaryRecord.java`, `PackagingSpecFullDto.java`, `ApprovalDocumentDetailDto.java`, `LotPpmAnalysisDto.java`, `DynamicScreenMetaResponse.java` |
| `sync` | 3 | 외부 Supabase ↔ 로컬 H2 테이블 동기화 컨트롤러/서비스 | `DataSyncController.java`, `DataSyncDownService.java`, `SupabaseSyncConfig.java` |
| `exception` | 2 | 전역 비즈니스 예외 정의 및 표준 HTTP JSON 에러 변환기 | `BusinessException.java`, `GlobalExceptionHandler.java` |
| `event` | 3 | 엔티티 변경 이벤트 발행 및 비동기 알림 리스너 | `EntityChangeEvent.java`, `NotificationEvent.java`, `NotificationEventListener.java` |
| `scheduler` | 2 | 접속 로그 보관주기 정리 및 미회신 독촉 스케줄러 | `AccessLogRetentionScheduler.java`, `MailReminderScheduler.java` |
| `util` | 8 | AES 암호화, XSS 정제, 페이지네이션 가드, 업로드 타입 열거형, 기동 러너 | `EncryptionUtil.java`, `XssSanitizer.java`, `PageableUtils.java`, `UploadType.java`, `SystemStartupRunner.java` |

### 2.2 전체 컨트롤러 목록 (68개, 도메인 그룹별 분류)

> 모든 `controller/` 하위 68개 컨트롤러(587개 엔드포인트)에 클래스 Javadoc(`[기능 정의]`, `[주요 역할]`, `[접근 권한/격리 정책]`, `[연관 서비스/화면]`), `@Tag`, 메서드별 Javadoc 및 `@Operation`이 적용되어 있습니다.

#### 그룹 `01-인증·관리자`
| 컨트롤러 | 기본 URL | 주요 역할 | 연관 서비스 |
|---|---|---|---|
| `AuthController` | `/api/auth` | 로그인 세션 `/me`, 회원가입, 이메일 인증, 비밀번호 재설정(3단계), 계정 잠금해제/초기화 | `AuthService`, `PasswordResetService` |
| `AdminController` | `/api/admin/users` | 사용자 목록(수신자 주소록 포함), 승인, 활성 토글, 역할 변경, 수동 이메일 인증 | `AuthService`, `ManufacturerRepository`, `UserRepository` |
| `RoleManagementController` | `/api/admin/roles` | 역할(Role) 정의 CRUD, 메뉴/액션 동적 권한 관리, 변경 감사 로그 | `RoleService` |
| `AccessLogController` | `/api/logs/access` | 로그인/접속/IP/메뉴 접근 이력 조회 | `AccessLogService` |
| `AdminLogController` | `/api/admin/logs` | 주요 엔티티 변경 감사 로그(`AuditLog`) 조회 | `AuditLogService` |
| `PageLogController` | `/api/logs` | 프론트엔드 화면 이동(체류) 로그 기록 및 조회 | `AccessLogService` |
| `AdminSystemController` | `/api/admin/system` | DB 시퀀스 동기화, 시스템 진단/메타 점검(`ROLE_ADMIN`) | `SystemInitializationService`, `DataSyncController` |
| `DataManagementController` | `/api/admin/trash` | 소프트 삭제(휴지통) 항목 조회·복구·영구 삭제 | `DataManagementService` |
| `BugReportController` | `/api/bug-reports` | 사용자/전역 인터셉터 버그리포트 접수·상태 변경·오픈 건수 조회 | `BugReportService` |
| `SystemSettingController` | `/api/system-settings` | Resend API 키·발신자 등 동적 시스템 설정 저장/조회 및 테스트 메일 발송 | `SystemSettingService`, `EmailSender` |
| `SystemGuideController` | `/api/guides` | 메뉴별 도움말 및 규제 배너 가이드 조회(GET 공개)/관리(ADMIN) | `SystemPageGuideRepository` |
| `DebugController` | `/api/debug` | 관리자 전용 런타임 진단 엔드포인트 | `UserRepository` |
| `InternalDebugController` | `/api/internal` | 내부 테이블 레코드/상태 진단 | `JdbcTemplate` |

#### 그룹 `02-품목·포장사양`
| 컨트롤러 | 기본 URL | 주요 역할 | 연관 서비스 |
|---|---|---|---|
| `ProductController` | `/api/products` | 제품코드 마스터 CRUD, 마스터 제품 매핑(`/master/{itemCode}`), 엑셀 입출력, 이력(`ROLE_MANUFACTURER` 격리) | `ProductService`, `ExcelExportService`, `ExcelParsingService` |
| `ProductTestReportController` | `/api/products` | 제품별 시험성적서 첨부/조회 및 최신 성적서 관리 | `ProductService`, `FileStorageService` |
| `BrandController` | `/api/brands` | 자사/취급 브랜드 마스터 관리 및 브랜드 로고 서빙 | `BrandRepository`, `FileStorageService` |
| `ManufacturerController` | `/api/manufacturers` | 제조사 마스터 CRUD, 검색, 카테고리 연계, 담당자 정보 | `ManufacturerService` |
| `ManufacturerInviteController` | `/api/manufacturers` | 협력 제조사 회원가입·서류 업로드 초대 토큰 발급/검증 | `ManufacturerInviteService` |
| `ManufacturerCategoryController` | `/api/manufacturer-categories` | 제조사 분류(화장품/의료기기/부자재 등) 마스터 관리 | `ManufacturerCategoryRepository` |
| `PackagingSpecificationController` | `/api/packaging-specs` | 품목별 포장사양서(단상자/내박스/아웃박스/팔레트), BOM, 개정 이력 및 엑셀 출력 (`ROLE_MANUFACTURER` 격리) | `PackagingSpecService`, `PackagingSpecExportService` |
| `SpaceRatioController` | `/api` | 국가별(KR/EU/US/JP/CN/TW) 과대포장 공간비율 계산, 적재 시뮬레이션 및 기준 규칙 관리 | `SpaceRatioService`, `SpaceRatioRuleService`, `SpaceRatioOptimizer` |
| `BomCategoryController` | `/api/admin/bom-categories` | 포장재/부자재 BOM 분류 코드 관리 | `BomCategoryService` |
| `MasterDataController` | `/api/admin/master-data` | 부자재 마스터, 공통 사양(split view), 포장공정 템플릿, 유통채널 CRUD (`ROLE_RESPONSIBLE_SALES` 동적 권한 지원) | `MasterDataService` |
| `ChannelNoteConfigController` | `/api` | 유통채널별 포장 특이사항 카테고리 및 안내 문구 설정 | `ChannelNoteCategoryRepository`, `ChannelSpecialNoteRepository` |
| `SalesChannelController` | `/api/admin/master-data/sales-channels` | 유통채널 마스터 및 채널별 아웃박스 예시 스티커 이미지(`ChannelStickerImage`) 관리 | `SalesChannelService` |
| `IngredientSafetyController` | `/api/quality/ingredients` | 규제 원료 성분 한도, 주의사항 규칙 및 규제 변경 이력 | `ProductIngredientService`, `IngredientPrecautionService` |
| `ComplianceScanController` | `/api/compliance` | 제품 전성분 규제 자동 스캔 및 규제 크롤러 트리거 | `ComplianceScanService`, `RegulatoryCrawlerService` |
| `MedicalDeviceProductController` | `/api/medical-devices` | 의료기기 등급/인허가/UDI 품목 마스터 관리 및 엑셀 내보내기 | `MedicalDeviceProductService` |

#### 그룹 `03-입고품질·생산감리`
| 컨트롤러 | 기본 URL | 주요 역할 | 연관 서비스 |
|---|---|---|---|
| `QualityReportController` | `/api/quality` | WMS 입고 원장 조회/완료판정, 부적합 통계, COA(국/영문) 업로드, `JdbcTemplate` 배치 COA 일괄 요청 및 독촉 | `WmsService`, `QualityReportService`, `EmailService` |
| `InspectionGradeCriteriaController` | `/api/quality-reports` | 보통/엄격/완화 검사 자동 전환 임계치 조회·수정 | `QualityReportService` |
| `LotPpmAnalyticsController` | `/api/quality-analytics` | 기간/제조사별 LOT PPM 불량률 및 클레임 근본원인 파레토 분석 | `LotRootCauseAnalysisService` |
| `SupplierManagementController` | `/api/quality/suppliers` | 승인 공급업체 목록(ASL), 4대 영역 평가, 품질협약(QAA) 관리 | `SupplierManagementService` |
| `ProductionAuditController` | `/api/production-audits` | 신제품 생산감리(수량/스티커/포장/성적서), 감리 요약, 대시보드 및 유통채널 포장 컨텍스트(`/packaging-context/{itemCode}`) | `ProductionAuditService`, `PackagingSpecService` |
| `ManufacturerAuditController` | `/api/manufacturer-audits` | 제조사 현장감사 계획/점검표/결과/첨부 및 감사 요약 대시보드 | `ManufacturerAuditService` |
| `AuditTemplateController` | `/api/audit-templates` | 제조사 감사 점검표 템플릿/그룹/항목 관리 | `AuditTemplateRepository` |
| `DocumentRequestManagementController` | `/api/document-requests` | 협력사 필수 품질서류 주기·만료 관리, 일괄/단건 독촉 및 제출 이력 | `DocumentRequestService` |
| `VendorUploadController` | `/api/vendor-upload` | 비회원 외부 제조사용 초대 토큰 기반 서류 조회 및 파일 업로드(`RateLimitFilter` 적용) | `DocumentRequestService`, `FileStorageService` |
| `FileServingController` | (루트 `/uploads/**`) | 인증 필수·IDOR 검증·Path Traversal 차단·DB/S3 자가복구(Self-Healing) 및 `ETag 304` 파일 서빙 | `FileStorageService`, `StoredFileRepository` |

#### 그룹 `04-클레임·NCR·CAPA·감사`
| 컨트롤러 | 기본 URL | 주요 역할 | 연관 서비스 |
|---|---|---|---|
| `ClaimController` | `/api/claims` | 고객 클레임 접수/대시보드/제조사 공유·조치이력 관리 (`ROLE_MANUFACTURER` 공유 클레임 격리) | `ClaimService` |
| `ComplaintSafetyController` | `/api/complaints/safety` | 클레임 연계 인체 유해사례 안전성 평가 및 규제 보고 연계 | `ComplaintSafetyService` |
| `NonConformanceController` | `/api/ncr` | 부적합 보고서(NCR) 격리·처분(Disposition)·조사·종결 관리 | `NonConformanceService` |
| `CapaController` | `/api/capa` | 시정/예방조치(CAPA) 원인분석·조치항목·효과성 검증·종결 관리 | `CapaService` |
| `ControlledDocumentController` | `/api/controlled-documents` | SOP·규정 등 관리문서 제·개정 워크플로우 및 배포 이력 | `ControlledDocumentService` |
| `TrainingController` | `/api/training` | 교육과정 개설, 이수/평가 등록, 효과성 검증 및 직무자격 매트릭스 | `TrainingService` |
| `TraceabilityController` | `/api/traceability` | LOT 양방향 추적, GS1/UDI 바코드 발급 및 외부 ERP/WMS 대사 | `TraceabilityService` |
| `InternalAuditController` | `/api/internal-audits` | 연간 내부심사·자체점검 계획, 체크리스트, 지적사항(Finding) 및 경영검토(MR) | `InternalAuditService` |
| `FacilityController` | `/api/facilities` | 설비/계측기 마스터, KOLAS 교정, 예방보전(PM) 및 청정환경 모니터링 | `FacilityService` |
| `RiskAssessmentController` | `/api/quality/risks` | ISO 14971 / FMEA 기반 위험관리 및 위험통제 조치 추적 | `RiskAssessmentService` |
| `DesignControlController` | `/api/quality/design-controls` | 의료기기 6단계 설계개발(DHF), RTM 추적 매트릭스 및 게이트 심의 | `DesignControlService` |
| `ChangeControlController` | `/api/quality/change-controls` | 변경관리(Change Request), CCB 심의, 영향평가 및 효과성 확인 | `ChangeControlService` |
| `VigilanceRecallController` | `/api` | MFDS/FDA/EU MDR 이상사례 규제보고 및 제품 회수(Recall) 100% 수량 대사 | `VigilanceRecallService` |
| `OfficialRecordPolicyController` | `/api/official-records` | 21 CFR Part 11 전자서명/재인증, Part 11 적합성 체크, 공식 기록 보존 정책 | `OfficialRecordPolicyService` |
| `CsvValidationController` | `/api/csv-validation` | GAMP 5 컴퓨터 시스템 밸리데이션(CSV) IQ/OQ/PQ 프로토콜 및 Go-Live 승인 | `CsvValidationService` |

#### 그룹 `05-전자결재·동적화면·공통`
| 컨트롤러 | 기본 URL | 주요 역할 | 연관 서비스 |
|---|---|---|---|
| `ApprovalController` | `/api/approvals` | 결재함 조회, 미읽음 카운트(`/unread-counts` 권한방어), 기안, 결재/반려/전결 (`ROLE_MANUFACTURER` 차단) | `ApprovalService` |
| `ApprovalAdminController` | (복합 경로) | 결재 문서유형, 결재선 템플릿, 결재 알림 규칙 관리 (`ROLE_ADMIN` 전용) | `ApprovalAdminService` |
| `DepartmentController` | (복합 경로) | 사내 부서 조직도 CRUD 및 부서별 기본 역할(`DepartmentRole`) 매핑 | `DepartmentService` |
| `AnnouncementController` | `/api/announcements` | 전체 공지사항 CRUD, 카테고리 관리 및 공지 이메일 발송 | `AnnouncementService`, `AnnouncementCategoryService` |
| `NotificationController` | `/api/notifications` | 개인 수신 알림 조회, 읽음/삭제 처리 및 미읽음 카운트 | `NotificationService` |
| `NotificationSettingController` | `/api/notifications/settings` | 사용자별 알림 수신 채널 및 이벤트 설정 관리 | `NotificationService` |
| `MailCategoryController` | `/api/mail-categories` | 제조사 안내 메일 분류 카테고리 관리 | `MailCategoryService` |
| `MailDispatchHistoryController` | `/api/mail-histories` | 발송 완료 메일 이력 및 상세 본문/수신자 조회 | `MailDispatchHistoryService` |
| `MailTemplateController` | `/api/mail-templates` | 재사용 가능한 HTML 안내 메일 템플릿 CRUD | `MailTemplateService` |
| `DashboardController` | `/api/dashboard` | 메인·품질·품목·생산감리 통합 대시보드 집계 데이터 제공 | `DashboardService` |
| `DashboardLayoutController` | `/api/dashboard-layouts` | 사용자별 대시보드 카드/위젯 배치 커스터마이징 저장 | `DashboardLayoutRepository` |
| `DynamicDashboardController` | `/api/dynamic/dashboards` | 위젯 카탈로그 기반 동적 대시보드 설정 및 집계 실행 | `DynamicDashboardService` |
| `DynamicMenuController` | `/api/dynamic/menus` | 사이드바 메뉴 계층 트리, 순서 일괄 변경, 역할별 메뉴 권한(`VIEW`/`EDIT`) | `DynamicMenuService` |
| `DynamicScreenController` | `/api/dynamic/screens` | 노코드 동적 화면(제품 메타 그리드·클레임 다이나믹 분석 등) 정의 및 개인 뷰 조회/저장 | `DynamicScreenService` |
| `RootController` | `/` | 루트 헬스/초기 진입 응답 처리 | - |

---

## 3. 프론트엔드 아키텍처 맵 (`frontend/src/`)

### 3.1 디렉토리별 구조 요약표

> **참고 (`services/api` 위치)**: 이 프론트엔드는 별도 `src/services/` 폴더 없이 **`frontend/src/api.jsx`** 단일 모듈이 Axios 인스턴스 설정, 전역 상단 프로그레스 바 연동, 백그라운드 폴링/오탐 버그리포트 필터링, SWR 메모리 캐시(`utils/swrCache.js`) 및 전체 백엔드 API 호출 함수를 통합 담당합니다.

| 디렉토리 / 파일 | 구성 수 | 주요 역할 | 핵심 파일 |
|---|---:|---|---|
| 루트 셸 & 진입점 | - | MDI 다중 탭 상태(비활성 탭 `visibility`/`inert` 보존 & 스크롤/데이터 유지), 좌측 사이드바 아코디언, 전역 Axios `LinearProgress`, 권한 훅, 전역 CSS | `App.jsx`, `main.jsx`, `api.jsx`, `usePermissions.js`, `index.css`, `index_new.css`, `DynamicScreenRenderer.jsx`, `DepartmentManagementTab.jsx` |
| Cloudflare 프록시 (`functions/` · `lib/`) | 5 | 동일 출처 보안 프록시(`/api/**`, `/uploads/**`, `/swagger-ui/**`, `/v3/**`), 다중 `Set-Cookie` 퍼스트파티 재작성(`SameSite=Lax`), SSE/바이너리 스트리밍 | `functions/api/[[path]].js`, `functions/uploads/[[path]].js`, `functions/swagger-ui/[[path]].js`, `functions/v3/[[path]].js`, `lib/cfProxy.js` |
| 페이지 (`*Page.jsx` 등) | 70 | 각 메뉴 라우트 키와 1:1 매칭되는 화면 (`lazyRetry` 코드 스플리팅 적용) | `DashboardPage.jsx`, `ProductListPage.jsx`, `QualityManagementPage.jsx`, `ProductionAuditPage.jsx`, `CoaRequestHistoryPage.jsx`, `ClaimManagementPage.jsx`, `ApprovalInboxPage.jsx`, `ApiDocsPage.jsx` 등 |
| 모달 (`*Modal.jsx` 등) | 29 | 메일 미리보기/발송, 검색 팝업, 과대포장 검증, 검사기준 설정, 전자서명·결재, 파일 미리보기 | `CoaRequestPreviewModal.jsx`, `CoaRequestHistoryModal.jsx`, `ProductSpaceRatioCheckModal.jsx`, `ControlSampleLabelModal.jsx`, `CommonFilePreviewModal.jsx` 등 |
| 드로어 (`*Drawer.jsx`) | 12 | 우측 슬라이드 상세/편집 워크스페이스 | `StandardWorkspaceDrawer.jsx`, `ProductDrawer.jsx`, `QualityDetailDrawer.jsx`, `ProductionAuditDrawer.jsx`, `ClaimDrawer.jsx`, `ApprovalDetailDrawer.jsx` 등 |
| `components/common/` | 22 | AG-Grid 공용 래퍼(`DataGrid.jsx`), 통합 로딩 뷰(`CommonLoadingView.jsx`), 타사 오발송 방지 이메일 자동완성(`ManufacturerRecipientAutocomplete.jsx`), 포털(`ModalPortal.jsx`), 줌 보정 셀렉트(`PortalSelectCellEditor.jsx`), 오류 경계 | `DataGrid.jsx`, `CommonLoadingView.jsx`, `ManufacturerRecipientAutocomplete.jsx`, `ModalPortal.jsx`, `PortalSelectCellEditor.jsx`, `GlobalErrorBoundary.jsx`, `ColumnVisibilityToggle.jsx`, `FilterPresetManager.jsx` |
| `components/dashboard/` | 10+1 | 분석 대시보드 셸, 차트/요약 카드, 상세 리스트 모달 | `AnalyticsDashboardShell.jsx`, `ChartCard.jsx`, `SummaryCardRow.jsx`, `DashboardFilterBar.jsx`, `StatusBadgeRenderer.jsx` |
| `components/dynamic/` | 5 | 노코드 동적 화면·대시보드·그리드·필터·상세 렌더러 | `DynamicGrid.jsx`, `DynamicFilterBar.jsx`, `DynamicDetailDrawer.jsx`, `DynamicFormModal.jsx`, `DynamicDashboardView.jsx` |
| `hooks/` | 8 | 2프레임 페인트 완료 로딩 해제(`useDataLoading.js`), MDI 탭 복귀 시 AG-Grid 오버레이/셀 복구(`useGridTabRecovery.js`), 상태 영속화 | `useDataLoading.js`, `useGridTabRecovery.js`, `useGridStatePersistence.js`, `useQualityManagement.js`, `useDateRangePreset.jsx`, `useFormDraft.js`, `useIsMobile.js`, `useResponsiveGridColumns.js` |
| `utils/` | 10 | MDI 탭 상태 인메모리 저장소(`tabStateStore.js`), 포장 공간비율/박스 적재 계산, 바코드 생성, 이미지 압축, SWR 캐시, 전역 에러 리스너 | `tabStateStore.js`, `packagingRatioCalculator.js`, `packingCalculator.js`, `swrCache.js`, `globalErrorListener.js`, `imageCompressor.js`, `approvalDeepLink.js`, `barcodeGenerator.jsx` |
| `e2e/` & `scripts/` (Playwright QA) | 9 | 로컬(`qa:local`)·실운영 읽기전용(`qa:prod`) E2E 스위트 5종 및 Markdown 리포트 생성기(`qa-reports/qa_report_latest.md`) | `playwright.config.js`, `scripts/run-local-qa.mjs`, `scripts/generate-qa-md-report.mjs`, `e2e/01~05*.spec.js`, `e2e/helpers/qaHelpers.js` |
| `config/` & `constants/` & `context/` & `guides/` | 6 | 메뉴·권한 단일 원천 레지스트리, 라우트 이탈 가드 컨텍스트, 검사등급·감리 상수, 화면 도움말 | `config/menuRegistry.js`, `context/NavigationGuardContext.jsx`, `constants/inspectionLevel.js`, `constants/productionAuditCategories.js`, `constants/statusBadge.js`, `guides/pageGuides.js` |

### 3.2 주요 화면 · 공용 컴포넌트 ↔ 백엔드 API 매핑표

| 업무 영역 | 프론트엔드 화면 / 공용 컴포넌트 | 주요 `api.jsx` 함수 / 엔드포인트 | 연관 백엔드 컨트롤러 |
|---|---|---|---|
| **인증·공통·대시보드** | `LoginPage.jsx`, `ChangePasswordModal.jsx`, `DashboardPage.jsx`, `App.jsx` | `/api/auth/login`, `getCurrentUser` (`/api/auth/me`), `getDashboardStats` (`/api/dashboard/stats`), `fetchDynamicMenusTree` (`/api/dynamic/menus`) | `AuthController`, `DashboardController`, `DynamicMenuController` |
| **전자결재·알림·공지** | `ApprovalInboxPage.jsx`, `ApprovalDetailDrawer.jsx`, `ApprovalDocTypeManagementPage.jsx`, `ApprovalTemplateBuilderPage.jsx`, `AnnouncementManagementPage.jsx`, `NotificationListPage.jsx` | `fetchApprovalUnreadCounts` (`/api/approvals/unread-counts`, 권한자 전용 가드), `/api/approvals/**`, `/api/approval-doc-types/**`, `/api/approval-templates/**`, `/api/announcements/**`, `/api/notifications/**` | `ApprovalController`, `ApprovalAdminController`, `AnnouncementController`, `NotificationController` |
| **제품·BOM·포장사양** | `ProductListPage.jsx`, `ProductDrawer.jsx`, `ProductDashboardPage.jsx`, `PackagingTemplatePage.jsx`, `OutboxSpecCalculatorPage.jsx`, `PackagingSpaceRatioCalculatorPage.jsx`, `ProductSpaceRatioCheckModal.jsx`, `SalesChannelManagement.jsx` | `/api/products/**`, `/api/packaging-specs/**`, `/api/space-ratio/**`, `/api/admin/master-data/**`, `/api/admin/master-data/sales-channels/**`, `/api/brands/**`, `/api/manufacturers/**` | `ProductController`, `PackagingSpecificationController`, `SpaceRatioController`, `MasterDataController`, `SalesChannelController`, `BrandController`, `ManufacturerController` |
| **규제 성분·의료기기** | `IngredientCompliancePage.jsx`, `MedicalDeviceManagementPage.jsx` | `/api/quality/ingredients/**`, `/api/compliance/**`, `/api/medical-devices/**` | `IngredientSafetyController`, `ComplianceScanController`, `MedicalDeviceProductController` |
| **입고품질·성적서(COA)** | `QualityManagementPage.jsx`, `CoaRequestPreviewModal.jsx`, `CoaRequestHistoryPage.jsx`, `InspectionGradeCriteriaModal.jsx`, `ControlSampleLabelModal.jsx`, `ManufacturerRecipientAutocomplete.jsx` | `getInboundData` (`/api/quality/inbound`), `requestCoaEmails` (`/api/quality/request-coa`), `getCoaRequestPreview` (`/api/quality/request-coa/preview`), `getCoaRequestHistory` (`/api/quality/coa-requests/history`), `sendCoaReminders` (`/api/quality/coa-requests/remind`), `getInboundLabelInfo`, `getInspectionGradeCriteria` | `QualityReportController`, `InspectionGradeCriteriaController`, `AdminController` (수신자 주소록) |
| **감리·협력사 서류** | `ProductionAuditPage.jsx`, `ProductionAuditDrawer.jsx`, `ProductionAuditDashboardPage.jsx`, `ManufacturerAuditPage.jsx`, `DocumentRequestManagementPage.jsx`, `VendorUploadPage.jsx`, `CommonFilePreviewModal.jsx` | `/api/production-audits/**` (`/packaging-context/{itemCode}` 포함), `/api/manufacturer-audits/**`, `/api/audit-templates/**`, `/api/document-requests/**`, `/api/vendor-upload/**`, `/uploads/**` | `ProductionAuditController`, `ManufacturerAuditController`, `AuditTemplateController`, `DocumentRequestManagementController`, `VendorUploadController`, `FileServingController` |
| **클레임·NCR·CAPA·eQMS** | `ClaimManagementPage.jsx`, `ClaimDashboardPage.jsx`, `LotPpmDashboardPage.jsx`, `ComplaintSafetyManagementPage.jsx`, `NonConformanceManagementPage.jsx`, `CapaManagementPage.jsx`, `VigilanceRecallManagementPage.jsx`, `FacilityManagementPage.jsx`, `InternalAuditManagementPage.jsx`, `RiskManagementPage.jsx`, `DesignControlManagementPage.jsx`, `ChangeControlManagementPage.jsx`, `OfficialRecordPolicyPage.jsx`, `CsvValidationPage.jsx` | `/api/claims/**`, `/api/quality-analytics/**`, `/api/complaints/safety/**`, `/api/ncr/**`, `/api/capa/**`, `/api/vigilance/**`, `/api/recalls/**`, `/api/facilities/**`, `/api/internal-audits/**`, `/api/quality/risks/**`, `/api/quality/design-controls/**`, `/api/quality/change-controls/**`, `/api/official-records/**`, `/api/csv-validation/**` | `ClaimController`, `LotPpmAnalyticsController`, `ComplaintSafetyController`, `NonConformanceController`, `CapaController`, `VigilanceRecallController`, `FacilityController`, `InternalAuditController`, `RiskAssessmentController`, `DesignControlController`, `ChangeControlController`, `OfficialRecordPolicyController`, `CsvValidationController` |
| **시스템 관리·동적 빌더** | `UserManagementPage.jsx`, `RoleManagementPage.jsx`, `ScreenMenuManagementPage.jsx`, `DynamicScreenRenderer.jsx`, `DashboardManagementPage.jsx`, `AccessLogPage.jsx`, `LogManagementPage.jsx`, `BugReportPage.jsx`, `TrashBinPage.jsx` | `/api/admin/users/**`, `/api/admin/roles/**`, `/api/dynamic/screens/**`, `/api/dynamic/menus/**`, `/api/dynamic/dashboards/**`, `/api/logs/**`, `/api/admin/logs/**`, `/api/bug-reports/**`, `/api/admin/trash/**`, `/api/system-settings/**` | `AdminController`, `RoleManagementController`, `DynamicScreenController`, `DynamicMenuController`, `DynamicDashboardController`, `AccessLogController`, `AdminLogController`, `BugReportController`, `DataManagementController`, `SystemSettingController` |

---

## 4. 공용 인프라 & 유지보수 시 유의사항

1. **MDI 탭 상태 및 AG-Grid 복구 (`App.jsx` · `DataGrid.jsx` · `useGridTabRecovery.js`)**:
   - 열린 상단 MDI 탭은 닫기(`×`) 전까지 DOM에서 언마운트되지 않으며, 비활성 탭 복귀 시 `useGridTabRecovery`가 마지막 검색 조건/`rowData`/페이지를 보존한 채 `hideOverlay()` 및 `refreshCells()`를 재동기화합니다.
2. **프론트엔드 스타일링 규칙 (`index.css` · MUI · 인라인 `style`)**:
   - 이 프로젝트는 Tailwind CSS가 설치·컴파일되지 않습니다. 신규 UI 컴포넌트 작성 시 Tailwind 유틸리티 클래스를 절대 사용하지 말고 `index.css`, MUI `sx`, 또는 인라인 `style`을 사용하십시오.
3. **로딩 상태 & 전역 에러 리포터 (`api.jsx` · `CommonLoadingView.jsx` · `useDataLoading.js`)**:
   - `useDataLoading` 훅은 API 완료 후 2회의 `requestAnimationFrame` 뒤에 로딩 상태를 해제해 대용량 그리드/차트 가공 중에도 `CommonLoadingView`가 매끄럽게 유지되도록 합니다.
   - `api.jsx` 인터셉터는 로그인 `401`, 권한 `403`, 검증 `400`을 자동 `CRITICAL` 버그리포트 발송 대상에서 제외하고 `5xx`/네트워크 단절만 보고합니다.
4. **백엔드 보안 불변 파일 (`CLAUDE.md` & `SECURITY.md`)**:
   - `PreflightBypassFilter.java`는 프록시 환경 CORS 프리플라이트 우회 복원(`POST + _method`, `text/plain`)을 담당하므로 절대 수정하지 마십시오.
   - 제조사(`ROLE_MANUFACTURER`) IDOR 격리 및 `/uploads/**` 인증 필수 정책은 `SecurityConfig.java`와 각 도메인 컨트롤러/서비스가 공동 보증합니다.
5. **영구 자동 E2E QA 스위트 (`frontend/e2e/` & `frontend/scripts/`)**:
   - `npm run qa:local`: 격리 로컬 H2 백엔드(`--spring.profiles.active=ci`)와 `vite preview`를 자동 기동한 뒤 5개 E2E 스위트(`01`~`05`)를 실행하고 `qa-reports/qa_report_latest.md`를 생성한 뒤 프로세스를 자동 정리합니다.
   - `npm run qa:prod`: 실운영 사이트(`https://qms-test.kro.kr`) 대상 100% 읽기 전용 스모크 테스트를 실행합니다.
   - `npm run qa:report`: `qa-reports/results.json`을 파싱해 Markdown 오류 리포트를 재생성합니다.
