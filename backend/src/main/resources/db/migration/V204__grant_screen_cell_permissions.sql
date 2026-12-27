-- 제조사 평가표 조회 칸을 책임판매·품질·제조사 역할에 더한다. 다른 칸·값·역할은 바꾸지 않는다.
CREATE TABLE IF NOT EXISTS roles_backup_v204 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- MANUFACTURER_SCORECARD_VIEW
UPDATE roles SET allowed_permissions = '["MANUFACTURER_SCORECARD_VIEW"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_MANUFACTURER') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"MANUFACTURER_SCORECARD_VIEW"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_MANUFACTURER') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"MANUFACTURER_SCORECARD_VIEW"%';

-- 이미 있는 직접 만든 화면의 조회 칸을, 기본 화면 조회가 있는 사내 역할에 켠다.
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ','
    || (SELECT STRING_AGG('"dynScreen_' || screen_code || '":["VIEW"]', ',') FROM dynamic_screen WHERE is_active = TRUE AND screen_code NOT IN ('SCR_NOTION_PRODUCT', 'SCR_DYNAMIC_CLAIM'))
    || '}'
WHERE role_key NOT LIKE '%MANUFACTURER%' AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"dynScreen!_%' ESCAPE '!'
  AND EXISTS (SELECT 1 FROM dynamic_screen WHERE is_active = TRUE AND screen_code NOT IN ('SCR_NOTION_PRODUCT', 'SCR_DYNAMIC_CLAIM'))
  AND ((allowed_menus LIKE '%"dynScreenProduct":[%' AND SUBSTRING(SUBSTRING(allowed_menus, POSITION('"dynScreenProduct":[' IN allowed_menus)), 1,
          POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"dynScreenProduct":[' IN allowed_menus)))) LIKE '%"VIEW"%')
    OR (allowed_menus LIKE '%"dynScreenClaim":[%' AND SUBSTRING(SUBSTRING(allowed_menus, POSITION('"dynScreenClaim":[' IN allowed_menus)), 1,
          POSITION(']' IN SUBSTRING(allowed_menus, POSITION('"dynScreenClaim":[' IN allowed_menus)))) LIKE '%"VIEW"%'));

-- 품질 파트 역할의 포장 정보 조회 권한을 품질 담당자와 같게 둔다.
UPDATE roles SET allowed_permissions = '["PRODUCT_PACKAGING_VIEW"]'
WHERE role_key = 'ROLE_QUALITY_TEAM' AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"PRODUCT_PACKAGING_VIEW"]'
WHERE role_key = 'ROLE_QUALITY_TEAM' AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"PRODUCT_PACKAGING_VIEW"%';

-- 품질 역할의 속도 측정 메뉴 칸. 이미 항목이 있으면 그대로 둔다.
UPDATE roles SET allowed_menus = '{"systemBenchmark":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND (allowed_menus IS NULL OR TRIM(allowed_menus) IN ('', '{}'));
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"systemBenchmark":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND TRIM(allowed_menus) <> '{}'
  AND allowed_menus NOT LIKE '%"systemBenchmark"%';
