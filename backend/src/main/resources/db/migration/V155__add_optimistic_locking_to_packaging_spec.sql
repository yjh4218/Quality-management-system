-- V155: 포장사양서(packaging_specifications) 동시 편집 충돌 방어(낙관적 락 @Version) 컬럼 추가
-- H2 & PostgreSQL (Supabase) 상호 호환

ALTER TABLE packaging_specifications ADD COLUMN IF NOT EXISTS opt_lock_version BIGINT DEFAULT 0;
UPDATE packaging_specifications SET opt_lock_version = 0 WHERE opt_lock_version IS NULL;
