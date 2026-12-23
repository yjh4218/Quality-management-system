-- ci 프로필(create-drop)에는 엔티티가 아닌 보관 테이블이 없어 V181~V183 이 실패한다.
CREATE TABLE IF NOT EXISTS audit_logs_archive AS SELECT * FROM audit_logs WHERE FALSE;
