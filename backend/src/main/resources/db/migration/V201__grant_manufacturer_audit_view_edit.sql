-- 제조사 Audit 관리(manufacturerAudits)의 조회·수정 칸을 책임판매·품질 역할에 더한다. 다른 칸과 다른 역할은 바꾸지 않는다.
CREATE TABLE IF NOT EXISTS roles_backup_v201 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- VIEW 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":[]', '"manufacturerAudits":["VIEW"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":["', '"manufacturerAudits":["VIEW","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '%"manufacturerAudits":["%'
  AND SUBSTRING(SUBSTRING(allowed_menus, POSITION('"manufacturerAudits":[' IN allowed_menus)), 1,
                POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"manufacturerAudits":[' IN allowed_menus)))) NOT LIKE '%"VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAudits":["VIEW"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"manufacturerAudits"%';

-- EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":[]', '"manufacturerAudits":["EDIT"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":["', '"manufacturerAudits":["EDIT","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '%"manufacturerAudits":["%'
  AND SUBSTRING(SUBSTRING(allowed_menus, POSITION('"manufacturerAudits":[' IN allowed_menus)), 1,
                POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"manufacturerAudits":[' IN allowed_menus)))) NOT LIKE '%"EDIT"%';
