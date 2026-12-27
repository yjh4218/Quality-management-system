-- 제조사 평가표 조회 칸을 책임판매·품질·제조사 역할에 더한다. 다른 칸·값·역할은 바꾸지 않는다.
CREATE TABLE IF NOT EXISTS roles_backup_v204 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- MANUFACTURER_SCORECARD_VIEW
UPDATE roles SET allowed_permissions = '["MANUFACTURER_SCORECARD_VIEW"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_MANUFACTURER') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"MANUFACTURER_SCORECARD_VIEW"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_MANUFACTURER') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"MANUFACTURER_SCORECARD_VIEW"%';
