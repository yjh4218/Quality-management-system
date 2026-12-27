-- 책임판매·품질 역할에 감리 템플릿 조회 칸과 결재 상신 권한 4종을 더한다. 다른 칸·값·역할은 바꾸지 않는다.
CREATE TABLE IF NOT EXISTS roles_backup_v203 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- 감리 템플릿 조회 칸
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":[]', '"manufacturerAuditItems":["VIEW"]')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":["', '"manufacturerAuditItems":["VIEW","')
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '%"manufacturerAuditItems":["%'
  AND SUBSTRING(SUBSTRING(allowed_menus, POSITION('"manufacturerAuditItems":[' IN allowed_menus)), 1,
                POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"manufacturerAuditItems":[' IN allowed_menus)))) NOT LIKE '%"VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAuditItems":["VIEW"]}'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"manufacturerAuditItems"%';

-- APPROVAL_MFG_AUDIT_ENABLE
UPDATE roles SET allowed_permissions = '["APPROVAL_MFG_AUDIT_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"APPROVAL_MFG_AUDIT_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"APPROVAL_MFG_AUDIT_ENABLE"%';

-- APPROVAL_PROD_AUDIT_ENABLE
UPDATE roles SET allowed_permissions = '["APPROVAL_PROD_AUDIT_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"APPROVAL_PROD_AUDIT_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"APPROVAL_PROD_AUDIT_ENABLE"%';

-- APPROVAL_CLAIM_ENABLE
UPDATE roles SET allowed_permissions = '["APPROVAL_CLAIM_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"APPROVAL_CLAIM_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"APPROVAL_CLAIM_ENABLE"%';

-- APPROVAL_MARKET_RELEASE_ENABLE
UPDATE roles SET allowed_permissions = '["APPROVAL_MARKET_RELEASE_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"APPROVAL_MARKET_RELEASE_ENABLE"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"APPROVAL_MARKET_RELEASE_ENABLE"%';
