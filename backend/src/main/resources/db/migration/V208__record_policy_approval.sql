-- 보존 정책 승인: 마지막 편집자와 동시 수정 확인용 버전 칸을 더한다.
ALTER TABLE official_record_policies ADD COLUMN IF NOT EXISTS last_edited_by VARCHAR(100);
ALTER TABLE official_record_policies ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- 승인일 없이 승인자만 있는 값은 편집 때 자동으로 적힌 것이므로 비운다.
UPDATE official_record_policies SET approved_by = NULL WHERE approved_by IS NOT NULL AND effective_date IS NULL;
