-- V159: bug_reports 테이블에 개선 피드백(FEEDBACK), 환경(LOCAL/PROD), 스크린샷 경로 컬럼 추가 (H2 & PostgreSQL 호환)

ALTER TABLE bug_reports ADD COLUMN IF NOT EXISTS report_type VARCHAR(20) NOT NULL DEFAULT 'BUG';
ALTER TABLE bug_reports ADD COLUMN IF NOT EXISTS environment VARCHAR(20) DEFAULT 'PROD';
ALTER TABLE bug_reports ADD COLUMN IF NOT EXISTS screenshot_path VARCHAR(500);
