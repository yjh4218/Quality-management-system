# P2-3: Flyway 설정 정상화 및 170개 마이그레이션 Baseline 정리 전략

> **상태**: 보류 (2026-12-22). 기준선 통합(7d5b071)은 되돌렸습니다. 기존 운영 DB에서 Flyway 검증 실패로 기동하지 못하고 V165~V171이 적용되지 않는 것이 재현됐습니다. `validate-on-migrate`/`out-of-order` 운영 설정도 이전 값으로 복원했습니다.
> **현황 실측**: `backend/src/main/resources/db/migration/` 내 총 **170개** SQL 파일 (`V1`~`V166`, 신규 `V167` 포함)

## 1. 현황 및 리스크
- `application-prod.properties`: `spring.flyway.validate-on-migrate=false`, `spring.flyway.out-of-order=true` 설정으로 체크섬 불일치 및 역순 적용 오류를 숨기는 상태.
- `V19_1__...`, `V100+` 혼재 등으로 빈 DB에서 전체 재실행 시 순서/중복 DDL 위험이 존재.

## 2. 빈 DB용 단일 Baseline 전략
1. 운영/스테이징 PostgreSQL 17 기준 `pg_dump --schema-only --no-owner --no-privileges`로 최종 확정 스키마 추출.
2. 기존 `V1__`~`V167__` 파일을 `db/migration_legacy/` 아카이브로 보존.
3. 단일 기준선 파일 `db/migration/V1__baseline_schema.sql` 생성 (테이블·인덱스·제약조건·필수 시드 역할/권한 포함, 더미 데이터 제외).
4. 이후 모든 스키마 변경은 `V2__...`부터 순차 증가하며 `out-of-order=false`, `validate-on-migrate=true`를 강제.
5. CI(GitHub Actions)에서 Testcontainers **PostgreSQL 17 빈 DB** 기동 → Flyway `migrate` → Hibernate `ddl-auto=validate` 자동 검증.

## 3. 기존 out-of-order 이력이 있는 테스트/운영 DB 호환 전략
1. 전환 직전 대상 DB 전체 백업 및 `flyway_schema_history` 테이블 스냅샷 보관.
2. `flyway_schema_history`의 체크섬/버전 상태를 점검한 뒤, **기존 DB 전용 절차**:
   - 애플리케이션 배포 전 `flyway_schema_history`를 초기화(`TRUNCATE` 또는 별도 백업 테이블로 rename)하고,
   - `spring.flyway.baseline-version=1` + `spring.flyway.baseline-on-migrate=true`로 **1회성 baseline 마킹** 수행 (`V1__baseline_schema.sql` 재실행 방지).
   - 이후 `baseline-on-migrate=false`, `out-of-order=false`, `validate-on-migrate=true`로 전환하여 `V2__` 이상 신규 마이그레이션만 순차 적용.
3. 전환 중 다운타임 최소화: 점검 창(5~10분) 내 스키마 덤프 비교(`diff`) 완료 후 새 버전 앱 기동.

## 4. 승인 요청 사항
- 위 단일 Baseline(`V1__baseline_schema.sql`) 전략과 기존 DB 1회성 Baseline 마킹 절차 승인 시 구현 및 Testcontainers PostgreSQL 17 검증을 진행합니다.
