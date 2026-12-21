# P2-9: 삭제 불가 모듈(NCR·CAPA) 재설계 및 제품명 `_GENERAL` 접미사 분리 설계안

> **상태**: 설계안 제출 (승인 후 구현 진행)

---

## 1. NCR · CAPA 물리 삭제 대체: 논리 취소/폐기(`CANCELLED`/`VOIDED`) 워크플로우

### 1.1 배경
- ISO 13485 / 21 CFR Part 11 규제 요건상 부적합(NCR) 및 시정·예방조치(CAPA) 기록은 물리 삭제(`DELETE`)를 허용하지 않아야 함.
- 현재 오입력·중복 접수 건 처리를 위한 상태 전환 API가 없어 운영 불편 발생.

### 1.2 상태 모델 변경안
- `NcrStatus` / `CapaStatus`에 **`CANCELLED`(취소)** 및 **`VOIDED`(폐기)** 상태 추가 (또는 `CANCEL_REQUESTED` 승인 대기 중간 상태 포함):
  - `DRAFT` / `OPEN` → **`CANCELLED`** (사유 필수, 담당자 요청 + 부서장/QA 승인)
  - `IN_PROGRESS` / `VERIFICATION` → **`VOIDED`** (사유 필수, 품질책임자 승인 + 전자서명 필수)
  - `CLOSED` 건은 취소/폐기 **불가** (신규 NCR/CAPA로 정정 참조 연결).

### 1.3 필수 필드 및 감사 추적
- 컬럼 추가(마이그레이션): `cancel_reason TEXT`, `cancelled_by VARCHAR(100)`, `cancelled_at TIMESTAMP`, `cancel_approved_by VARCHAR(100)`, `cancel_approved_at TIMESTAMP`.
- 모든 상태 전환 시 `AuditLog` HMAC 체인에 `oldValue` / `newValue` / `cancel_reason` 기록.
- 직무 분리(P2-8) 적용: **취소 요청자 ≠ 취소 승인자** (`ROLE_ADMIN` 예외 없음).

### 1.4 API 설계안
- `POST /api/ncrs/{id}/request-cancel` (`{ reason }`) → `CANCEL_REQUESTED`
- `POST /api/ncrs/{id}/approve-cancel` (`{ comment }`) → `CANCELLED`/`VOIDED` (요청자 본인 호출 시 `403`)
- `POST /api/capas/{id}/request-cancel`, `POST /api/capas/{id}/approve-cancel` 동일 패턴.
- 목록 기본 조회에서 `CANCELLED`/`VOIDED`는 필터 토글(기본 숨김, "취소/폐기 포함" 체크 시 조회)로 노출.

---

## 2. 제품명 `_GENERAL` 접미사 분리 (저장명 vs 표시명)

### 2.1 배경
- 서버가 내부 구분용으로 제품명 뒤에 `_GENERAL` 접미사를 자동 부여하여 화면·PDF·라벨·검색 결과에 불필요한 접미사가 노출될 수 있음.

### 2.2 스키마 및 API 분리안
- `products` 테이블 컬럼 분리:
  - 기존 `product_name`: 순수 공식 **저장명**(접미사 제거)
  - 신규 `product_variant` (예: `GENERAL`, `SET`, `EXPORT`, 기본값 `GENERAL`): 구분 코드 컬럼 분리
  - 응답 DTO에 `displayName` 계산 필드 제공 (필요 시 `productName` + 구분 라벨을 UI에서만 조합).
- 서버 자동 접미사 부착 로직 전면 제거 (`product_name` 저장 시 그대로 저장, 구분값은 `product_variant`로만 관리).

### 2.3 기존 데이터 이관 계획
1. `products` 테이블에 `product_variant VARCHAR(50) DEFAULT 'GENERAL'` 컬럼 추가.
2. `product_name LIKE '%_GENERAL'` 인 행에 대해:
   - `product_variant = 'GENERAL'` 확인
   - `product_name = REGEXP_REPLACE(product_name, '_GENERAL$', '')` 로 정리하기 전, **동일 `item_code`/유니크 제약 충돌 여부 드라이런 검증**.
3. 프론트엔드 목록·상세·포장사양서 PDF·엑셀 내보내기는 `productName`과 필요 시 `productVariant` 배지를 분리 렌더링.
