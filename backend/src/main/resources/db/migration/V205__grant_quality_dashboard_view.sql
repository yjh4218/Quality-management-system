-- 품질 담당자 역할에 입고 품질 검사 대시보드 조회 칸을 더한다. 다른 칸·값·역할은 바꾸지 않는다.
CREATE TABLE IF NOT EXISTS roles_backup_v205 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

UPDATE roles SET allowed_menus = '{"qualityDashboard":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND (allowed_menus IS NULL OR TRIM(allowed_menus) IN ('', '{}'));
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityDashboard":[]', '"qualityDashboard":["VIEW"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityDashboard":["', '"qualityDashboard":["VIEW","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '%"qualityDashboard":["%'
  AND SUBSTRING(SUBSTRING(allowed_menus, POSITION('"qualityDashboard":[' IN allowed_menus)), 1,
      POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"qualityDashboard":[' IN allowed_menus)))) NOT LIKE '%"VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityDashboard":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND TRIM(allowed_menus) <> '{}'
  AND allowed_menus NOT LIKE '%"qualityDashboard"%';
