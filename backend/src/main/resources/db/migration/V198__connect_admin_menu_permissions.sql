-- V198: 관리·기준정보 API 를 권한 화면의 칸으로 검사하면서, 지금 서버가 허용하는 결과와 같게 칸을 맞춘다.
-- 조회 칸은 넣지 않아 메뉴 표시는 바뀌지 않는다.
-- 되돌릴 때는 roles_backup_v198 의 값을 새 마이그레이션으로 되넣는다.
CREATE TABLE IF NOT EXISTS roles_backup_v198 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- channelNoteConfig: EDIT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"channelNoteConfig":[]', '"channelNoteConfig":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"channelNoteConfig":["', '"channelNoteConfig":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"channelNoteConfig":["EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"channelNoteConfig":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"channelNoteConfig"%';

-- documentRequests: EDIT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"documentRequests":[]', '"documentRequests":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"documentRequests":["', '"documentRequests":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"documentRequests":["EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"documentRequests":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"documentRequests"%';

-- mailTemplates: EDIT, DELETE
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"mailTemplates":[]', '"mailTemplates":["EDIT","DELETE"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"mailTemplates":["', '"mailTemplates":["EDIT","DELETE","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"mailTemplates":["EDIT","DELETE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"mailTemplates":["EDIT","DELETE"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"mailTemplates"%';

-- notificationSettings: EDIT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"notificationSettings":[]', '"notificationSettings":["EDIT"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"notificationSettings":["', '"notificationSettings":["EDIT","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"notificationSettings":["EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"notificationSettings":["EDIT"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"notificationSettings"%';

-- bomMaster: EDIT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"bomMaster":[]', '"bomMaster":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"bomMaster":["', '"bomMaster":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"bomMaster":["EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"bomMaster":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"bomMaster"%';

-- packagingTemplates: EDIT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"packagingTemplates":[]', '"packagingTemplates":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"packagingTemplates":["', '"packagingTemplates":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"packagingTemplates":["EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"packagingTemplates":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"packagingTemplates"%';

-- salesChannels: EDIT
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"salesChannels":[]', '"salesChannels":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"salesChannels":["', '"salesChannels":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"salesChannels":["EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"salesChannels":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"salesChannels"%';

-- 브랜드·유통 채널의 수정·삭제는 지금 서버가 관리자만 허용한다. 기본값 그대로인 역할에서 칸을 뺀다.
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"brands":["VIEW","EDIT","DELETE"]', '"brands":["VIEW"]')
WHERE role_key = 'ROLE_RESPONSIBLE_SALES';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"salesChannels":["VIEW","EDIT","DELETE"]', '"salesChannels":["VIEW"]')
WHERE role_key = 'ROLE_RESPONSIBLE_SALES';
