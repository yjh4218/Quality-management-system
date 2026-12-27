-- V200: CAPA·NCR·불만·시설·내부심사·공식 원본·회수 등 13개 화면의 API 를 권한 화면의 칸으로 검사한다.
-- 칸으로 바꿔도 승인표와 같은 결과가 되도록 기본 역할의 칸만 맞춘다. 다른 역할과 다른 칸은 건드리지 않는다.
-- 되돌릴 때는 roles_backup_v200 의 값을 새 마이그레이션으로 되넣는다.
CREATE TABLE IF NOT EXISTS roles_backup_v200 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- 책임판매관리자: CAPA·NCR 승인 추가
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"capaManagement":[' IN allowed_menus) + 17) || '"APPROVE"' || CASE WHEN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)) - 1) = '' THEN '' ELSE ',' END || SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"capaManagement":[' IN allowed_menus) > 0 AND POSITION('"APPROVE"' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)) - 1)) = 0;
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"capaManagement":["APPROVE"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND TRIM(allowed_menus) LIKE '{%_}' AND POSITION('"capaManagement":[' IN allowed_menus) = 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"ncrManagement":[' IN allowed_menus) + 16) || '"APPROVE"' || CASE WHEN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)) - 1) = '' THEN '' ELSE ',' END || SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"ncrManagement":[' IN allowed_menus) > 0 AND POSITION('"APPROVE"' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)) - 1)) = 0;
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"ncrManagement":["APPROVE"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND TRIM(allowed_menus) LIKE '{%_}' AND POSITION('"ncrManagement":[' IN allowed_menus) = 0;

-- 책임판매관리자: 승인표에 없는 칸 제거
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"capaManagement":[' IN allowed_menus) + 17)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)) - 1), ',"EDIT"', ''), '"EDIT",', ''), '"EDIT"', '')
    || SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)))
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"capaManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"capaManagement":[' IN allowed_menus) + 17)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)))
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"capaManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"ncrManagement":[' IN allowed_menus) + 16)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)))
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"ncrManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 28)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29)) - 1), ',"EDIT"', ''), '"EDIT",', ''), '"EDIT"', '')
    || SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29)))
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"complaintSafetyManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 28)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29)))
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"complaintSafetyManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"vigilanceRecallManagement":[' IN allowed_menus) + 28)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"vigilanceRecallManagement":[' IN allowed_menus) + 29, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"vigilanceRecallManagement":[' IN allowed_menus) + 29)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"vigilanceRecallManagement":[' IN allowed_menus) + 29 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"vigilanceRecallManagement":[' IN allowed_menus) + 29)))
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND POSITION('"vigilanceRecallManagement":[' IN allowed_menus) > 0;

-- 품질: 해당 API 가 없는 삭제 칸 제거
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"capaManagement":[' IN allowed_menus) + 17)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)))
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND POSITION('"capaManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"ncrManagement":[' IN allowed_menus) + 16)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)))
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND POSITION('"ncrManagement":[' IN allowed_menus) > 0;

-- 디바이스: 승인표에 없는 삭제 칸 제거
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"capaManagement":[' IN allowed_menus) + 17)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"capaManagement":[' IN allowed_menus) + 18)))
WHERE role_key IN ('ROLE_DEVICE') AND POSITION('"capaManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"ncrManagement":[' IN allowed_menus) + 16)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"ncrManagement":[' IN allowed_menus) + 17)))
WHERE role_key IN ('ROLE_DEVICE') AND POSITION('"ncrManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 28)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"complaintSafetyManagement":[' IN allowed_menus) + 29)))
WHERE role_key IN ('ROLE_DEVICE') AND POSITION('"complaintSafetyManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"facilityManagement":[' IN allowed_menus) + 21)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"facilityManagement":[' IN allowed_menus) + 22, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"facilityManagement":[' IN allowed_menus) + 22)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"facilityManagement":[' IN allowed_menus) + 22 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"facilityManagement":[' IN allowed_menus) + 22)))
WHERE role_key IN ('ROLE_DEVICE') AND POSITION('"facilityManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"internalAuditManagement":[' IN allowed_menus) + 26)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"internalAuditManagement":[' IN allowed_menus) + 27, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"internalAuditManagement":[' IN allowed_menus) + 27)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"internalAuditManagement":[' IN allowed_menus) + 27 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"internalAuditManagement":[' IN allowed_menus) + 27)))
WHERE role_key IN ('ROLE_DEVICE') AND POSITION('"internalAuditManagement":[' IN allowed_menus) > 0;
UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, POSITION('"officialRecords":[' IN allowed_menus) + 18)
    || REPLACE(REPLACE(REPLACE(SUBSTRING(allowed_menus, POSITION('"officialRecords":[' IN allowed_menus) + 19, POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"officialRecords":[' IN allowed_menus) + 19)) - 1), ',"DELETE"', ''), '"DELETE",', ''), '"DELETE"', '')
    || SUBSTRING(allowed_menus, POSITION('"officialRecords":[' IN allowed_menus) + 19 - 1 + POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"officialRecords":[' IN allowed_menus) + 19)))
WHERE role_key IN ('ROLE_DEVICE') AND POSITION('"officialRecords":[' IN allowed_menus) > 0;
