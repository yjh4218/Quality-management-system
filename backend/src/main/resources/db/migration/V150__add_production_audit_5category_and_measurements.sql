-- [Phase 2] 신제품 생산감리 5대 사진 분류 및 측정값 컬럼 확장 (하위 호환 유지)
ALTER TABLE production_audit ADD COLUMN IF NOT EXISTS inbox_images TEXT;
ALTER TABLE production_audit ADD COLUMN IF NOT EXISTS outbox_images TEXT;
ALTER TABLE production_audit ADD COLUMN IF NOT EXISTS pallet_images TEXT;
ALTER TABLE production_audit ADD COLUMN IF NOT EXISTS container_net_weight DOUBLE PRECISION;
ALTER TABLE production_audit ADD COLUMN IF NOT EXISTS pallet_total_height_mm DOUBLE PRECISION;
