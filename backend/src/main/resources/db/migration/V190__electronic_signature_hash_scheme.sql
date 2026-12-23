-- 2-6: 서명 해시 방식. NULL 이면 서버 문서 내용에 결속되지 않은 이전 방식 서명이다.
ALTER TABLE electronic_signatures ADD COLUMN IF NOT EXISTS content_hash_scheme VARCHAR(20);
