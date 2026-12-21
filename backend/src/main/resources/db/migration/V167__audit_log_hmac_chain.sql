-- P2-5: audit_logs HMAC 체인용 prev_hash 컬럼 추가
ALTER TABLE audit_logs ADD COLUMN IF NOT EXISTS prev_hash VARCHAR(64);
