# 06. 기초정보 정리 · 전사 대시보드 연계 & 파일 처리 정의서 (`1Q-L1`)

> **연계 4DX 선행지표**: **`1Q-L1`** (매주 1Q 설계·보안 산출물 2개 영역 문서화)  
> **목적**: 제품·브랜드·제조사·유통채널·BOM 마스터 정합성 규칙과 전사 대시보드 KPI 집계 원천, 그리고 다중 스토리지(`로컬 → DB stored_files / S3`) 기반 자가복구·보안 파일 서빙 구조를 정의합니다.

---

## 1. 전사 대시보드 연계 및 기초정보 마스터 구조

### 1.1 전사 대시보드(`DashboardPage.jsx`) API 및 KPI 연계 (`DashboardController.java`)

- **엔드포인트**:
  - `GET /api/dashboard` (`DashboardController.java:43-52`)
  - `GET /api/dashboard/stats` / `GET /api/dashboard/summary` (`DashboardController.java:61-70`)
- **권한 및 격리 (`DashboardController.java:22, 30`)**:
  - 인증 사용자 전체 허용(`@PreAuthorize("isAuthenticated()")`)하되, `ROLE_MANUFACTURER` 계정 접속 시 서버 측에서 **본인 소속 제조사 연관 품목·클레임·감리·입고 건으로만 필터링**하여 집계합니다.
- **기초정보 5대 축 연계**:
  1. **제품코드 마스터 (`products`)**: 활성 제품 수, 브랜드별 분포(`Brand.productCount` `@Formula`), 제품군(`COSMETICS` 등), 채널 매핑 현황을 집계합니다.
  2. **제조사 마스터 (`manufacturers`)**: 활성 제조사 수, 카테고리(`화장품`/`부자재`/`공산품`/`반려동물`) 구분, 스코어카드(감사 평균 점수 - 최근 1년 클레임 1건당 2점 감점, 최대 30점 감점 → A/B/C/D 등급 산출, `ManufacturerService.java:56-80`)를 제공합니다.
  3. **유통 채널 마스터 (`sales_channels`)**: 채널 코드(`OY`, `PX`, `JP-ON` 등), 파렛트 종류·적재 높이 한도(`maxStackHeightMm`), 유통기한 표기 형식(`expDateFormat`), 패드/각대 필수 여부(`padAndFrameRequired`), POP 필요 여부(`popRequired`), 채널 스티커 필수 여부(`channelStickerRequired`), 단상자/인박스/아웃박스 착인 기준을 관리합니다 (`SalesChannel.java:49-80`).
  4. **BOM 유형 & 구성품 BOM 마스터 (`bom_categories`, `master_packaging_materials`, `packaging_specifications`)**: 용기/캡/단상자/라벨 등 구성품 코드·재질·단가·중량을 표준화하고, 제품별 포장사양서 3개 시트(`기본정보/착인/적재`, `구성품 BOM 스냅샷`, `개정 이력`) 및 3D 적재/6개국 공간비율 검증(`PackagingSpaceRatioCalculatorPage`)과 연계합니다.
  5. **클레임 (`claims`)**: 접수일 기준 발생 추이, 제조사별 건수, `LOT PPM` 분석 및 대시보드(`ClaimDashboardPage`, `LotPpmDashboardPage`)의 원천 데이터를 제공합니다.

### 1.2 유통채널 규칙 ↔ 포장사양서 · 생산감리 자동 연계 흐름

1. 제품 등록/수정(`ProductDrawer.jsx`) 시 **판매 유통 채널**을 선택하면 `sales_channels`에 등록된 팔레트 규격, 소비기한 표기법, 패드/각대 기준, 채널 특이사항이 포장사양서(`packaging_specifications`) 비고 및 기준에 자동 매핑됩니다.
2. 추후 2Q `신제품 생산감리(ProductionAuditController.java:82-87)`에서 `/api/production-audits/packaging-context/{itemCode}`를 호출하면 해당 품목에 연결된 유통채널의 **스티커 필수 여부 및 예시 스티커 이미지**가 감리 드로어에 즉시 표시됩니다.

---

## 2. 파일 업로드 · DB 영구 보존 · 보안 서빙 정의서

### 2.1 파일 업로드 검증 및 저장 파이프라인 (`FileStorageService.java`)

| 단계 | 처리 모듈 / 라인 | 적용 규칙 및 보안 통제 |
|---|---|---|
| **1. 용량 제한** | `FileStorageService.java:48`, `application-prod.properties:23-24` | 단일 파일 최대 **`10MB`** (`MAX_FILE_SIZE = 10 * 1024 * 1024`), Multipart 전체 요청 최대 **`15MB`** |
| **2. MIME·확장자 검증** | `FileStorageService.java:9, 35, 47, 79-90` | Apache `Tika` 매직 넘버 검사 + 화이트리스트 확장자(PNG, JPG, WEBP, GIF, PDF, XLSX 등) 검증; **SVG/XML 스크립트 공격 위험 파일은 기동 시 `@PostConstruct`에서 `isolated/` 디렉터리로 자동 격리** |
| **3. Path Traversal 차단** | `FileServingController.java:92-97`, `FileStorageService.java:35` | `..` 포함 및 정규화(`Paths.get(...).normalize()`) 후 절대경로·상위 디렉터리 이탈 시 **`403 Forbidden`** 즉시 차단 |
| **4. 1차 로컬 + 2차 영구 백업** | `FileStorageService.java:34-39`, `StoredFile.java:20-51` | 로컬 `/app/uploads`에 저장해 0ms 서빙을 보장하면서, 비동기 데몬 스레드풀(4 스레드)로 **PostgreSQL `stored_files`(`BYTEA`)** 또는 **S3 호환 스토리지**에 영구 백업 |
| **5. 컨테이너 재기동 자가복구** | `FileStorageService.java:36, 117`, `FileServingController.java:117-121` | 컨테이너 재배포로 로컬 `/app/uploads`가 초기화되어도 부팅 3초 후 Set 기반 `O(1)` 배치 복원 및 요청 시 `loadResourceOrRestore()`로 `stored_files`/S3에서 즉각 복원 |

> **운영 용량 가이드 (`1Q DB 거버넌스` 연계)**: 외부 Supabase 무료 티어(`500MB`) 테스트 환경에서는 `Get /api/admin/system/storage-stats` (`FileServingController.java:192-196`, `ROLE_ADMIN` 전용)로 `stored_files` 점유량을 상시 모니터링하고, 사내 이관 후에는 `STORAGE_TYPE=s3` (사내 NAS/MinIO) 또는 사내 영구 볼륨(PVC)으로 전환합니다.

### 2.2 보안 파일 서빙 & 캐싱 (`FileServingController.java:67-186`)

```text
[GET /uploads/{path}]
   │
   ├─(1) URI 디코딩 + Path Traversal 검사 ('..' / 절대경로) ──▶ 위반 시 403 Forbidden
   ├─(2) SecurityContext 인증 여부 검사                     ──▶ 비로그인 시 401 Unauthorized
   ├─(3) ROLE_MANUFACTURER 권한 격리 (canManufacturerAccessFile)
   │      ├─ 내부 경로(/dms/, /audits/internal/, /internal/, /users/, /feedback/, /bug-reports/) 차단
   │      └─ 타 등록 제조사명 포함 경로 차단                 ──▶ 타사 접근 시 403 Forbidden
   ├─(4) loadResourceOrRestore(path) (로컬 디스크 → stored_files/S3 자가복구) ──▶ 미존재 시 404
   ├─(5) ETag ("{lastModified}_{contentLength}") 비교       ──▶ 일치 시 304 Not Modified
   └─(6) MIME & Disposition 결정
          ├─ 이미지·PDF: inline (CommonFilePreviewModal 고화질 렌더링)
          ├─ 그 외(.xlsx, .docx 등): attachment; filename*=UTF-8''... 강제 다운로드
          └─ 보안 헤더: X-Content-Type-Options: nosniff, CSP: default-src 'none'; frame-ancestors 'none'
```
