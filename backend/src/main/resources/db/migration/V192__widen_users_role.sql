-- V5 가 만든 role VARCHAR(50) 은 복수 역할(쉼표 구분) 저장이 PostgreSQL 에서 실패한다. V85 의 의도(255)로 맞춘다.
ALTER TABLE users ALTER COLUMN role SET DATA TYPE VARCHAR(255);
