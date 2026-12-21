-- P1-11: stored_files 소유 제조사 ID 컬럼 추가 (기존 미매핑 레코드는 NULL 유지 -> 제조사 Fail-Closed 차단)
ALTER TABLE stored_files ADD COLUMN IF NOT EXISTS manufacturer_id BIGINT;
