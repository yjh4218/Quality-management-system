-- V197: 권한 화면의 동작 칸(승인·메일 발송·내보내기·전자서명)을 추가한다.
-- 지금 서버가 허용하는 결과와 같은 칸만 넣는다. 기존 조회·수정·삭제 칸은 바꾸지 않는다.
-- 되돌릴 때는 roles_backup_v197 의 값을 새 마이그레이션으로 되넣는다.
CREATE TABLE IF NOT EXISTS roles_backup_v197 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- capaManagement: APPROVE
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"capaManagement":[]', '"capaManagement":["APPROVE"]')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"capaManagement":["', '"capaManagement":["APPROVE","')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"capaManagement":["APPROVE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"capaManagement":["APPROVE"]}'
WHERE role_key IN ('ROLE_QUALITY') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"capaManagement"%';

-- claims: SEND_MAIL, EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"claims":[]', '"claims":["SEND_MAIL","EXPORT"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"claims":["', '"claims":["SEND_MAIL","EXPORT","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"claims":["SEND_MAIL","EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"claims":["SEND_MAIL","EXPORT"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"claims"%';

-- claims: EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"claims":[]', '"claims":["EXPORT"]')
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"claims":["', '"claims":["EXPORT","')
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"claims":["EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"claims":["EXPORT"]}'
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"claims"%';

-- complaintSafetyManagement: APPROVE
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"complaintSafetyManagement":[]', '"complaintSafetyManagement":["APPROVE"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"complaintSafetyManagement":["', '"complaintSafetyManagement":["APPROVE","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"complaintSafetyManagement":["APPROVE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"complaintSafetyManagement":["APPROVE"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"complaintSafetyManagement"%';

-- mailTemplates: SEND_MAIL
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"mailTemplates":[]', '"mailTemplates":["SEND_MAIL"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"mailTemplates":["', '"mailTemplates":["SEND_MAIL","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"mailTemplates":["SEND_MAIL"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"mailTemplates":["SEND_MAIL"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"mailTemplates"%';

-- ncrManagement: APPROVE
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"ncrManagement":[]', '"ncrManagement":["APPROVE"]')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"ncrManagement":["', '"ncrManagement":["APPROVE","')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"ncrManagement":["APPROVE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"ncrManagement":["APPROVE"]}'
WHERE role_key IN ('ROLE_QUALITY') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"ncrManagement"%';

-- officialRecords: APPROVE, SIGN
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"officialRecords":[]', '"officialRecords":["APPROVE","SIGN"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"officialRecords":["', '"officialRecords":["APPROVE","SIGN","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"officialRecords":["APPROVE","SIGN"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"officialRecords":["APPROVE","SIGN"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"officialRecords"%';

-- officialRecords: SIGN
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"officialRecords":[]', '"officialRecords":["SIGN"]')
WHERE role_key IN ('ROLE_DEVICE') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"officialRecords":["', '"officialRecords":["SIGN","')
WHERE role_key IN ('ROLE_DEVICE') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"officialRecords":["SIGN"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"officialRecords":["SIGN"]}'
WHERE role_key IN ('ROLE_DEVICE') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"officialRecords"%';

-- products: EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":[]', '"products":["EXPORT"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_SALES') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":["', '"products":["EXPORT","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_SALES') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"products":["EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"products":["EXPORT"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_SALES') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"products"%';

-- quality: APPROVE, EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"quality":[]', '"quality":["APPROVE","EXPORT"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"quality":["', '"quality":["APPROVE","EXPORT","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"quality":["APPROVE","EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"quality":["APPROVE","EXPORT"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"quality"%';

-- quality: APPROVE, SEND_MAIL, EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"quality":[]', '"quality":["APPROVE","SEND_MAIL","EXPORT"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"quality":["', '"quality":["APPROVE","SEND_MAIL","EXPORT","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"quality":["APPROVE","SEND_MAIL","EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"quality":["APPROVE","SEND_MAIL","EXPORT"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"quality"%';

-- quality: EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"quality":[]', '"quality":["EXPORT"]')
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"quality":["', '"quality":["EXPORT","')
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"quality":["EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"quality":["EXPORT"]}'
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"quality"%';

-- qualityPhotoAudit: SEND_MAIL, EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":[]', '"qualityPhotoAudit":["SEND_MAIL","EXPORT"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["', '"qualityPhotoAudit":["SEND_MAIL","EXPORT","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["SEND_MAIL","EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityPhotoAudit":["SEND_MAIL","EXPORT"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit"%';

-- qualityPhotoAudit: EXPORT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":[]', '"qualityPhotoAudit":["EXPORT"]')
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["', '"qualityPhotoAudit":["EXPORT","')
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityPhotoAudit":["EXPORT"]}'
WHERE role_key IN ('ROLE_SALES', 'ROLE_MANUFACTURER') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit"%';

-- vigilanceRecallManagement: APPROVE
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"vigilanceRecallManagement":[]', '"vigilanceRecallManagement":["APPROVE"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_DEVICE') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"vigilanceRecallManagement":["', '"vigilanceRecallManagement":["APPROVE","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_DEVICE') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"vigilanceRecallManagement":["APPROVE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"vigilanceRecallManagement":["APPROVE"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_DEVICE') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"vigilanceRecallManagement"%';

-- 제조사 Audit 내보내기는 지금 조회 칸이 있는 역할이 쓸 수 있다.
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":["VIEW"', '"manufacturerAudits":["EXPORT","VIEW"');
