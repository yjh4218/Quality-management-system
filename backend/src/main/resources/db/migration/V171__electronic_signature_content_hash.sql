-- P2-6: 21 CFR Part 11 전자서명 문서 내용 해시 및 수정 시 재서명 필요 플래그 추가
ALTER TABLE electronic_signatures ADD COLUMN IF NOT EXISTS content_hash VARCHAR(64);
ALTER TABLE electronic_signatures ADD COLUMN IF NOT EXISTS requires_resign BOOLEAN NOT NULL DEFAULT FALSE;
