-- P2-4: regulatory_ingredients 길이 초과 가능 컬럼 TEXT 확장 및 PostgreSQL B-Tree 인덱스(2704B 제한) 충돌 방지
-- (H2 PostgreSQL 모드 호환을 위해 함수형 프리픽스 인덱스는 제외하고 기존 전체 컬럼 B-Tree 인덱스만 제거함.
--  PostgreSQL 17 운영 전환 시 필요 시 LEFT(korean_name, 255) / LEFT(inci_name, 255) 프리픽스 인덱스 또는 pg_trgm GIN 인덱스 적용)
DROP INDEX IF EXISTS idx_reg_ingr_korean_name;
DROP INDEX IF EXISTS idx_reg_ingr_inci_name;
DROP INDEX IF EXISTS idx_reg_korean;
DROP INDEX IF EXISTS idx_reg_inci;

ALTER TABLE regulatory_ingredients ALTER COLUMN inci_name TYPE TEXT;
ALTER TABLE regulatory_ingredients ALTER COLUMN korean_name TYPE TEXT;
ALTER TABLE regulatory_ingredients ALTER COLUMN cas_number TYPE TEXT;
ALTER TABLE regulatory_ingredients ALTER COLUMN synonym TYPE TEXT;
