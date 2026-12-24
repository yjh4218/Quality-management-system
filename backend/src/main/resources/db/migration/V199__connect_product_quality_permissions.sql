-- V199: 제품·제조사·생산감리·입고·클레임 API 를 권한 화면의 칸으로 검사한다.
-- 제품 조회·포장사양·업체명·변경 이력의 기본값은 승인된 전환표를 따른다.
-- 되돌릴 때는 roles_backup_v199 의 값을 새 마이그레이션으로 되넣는다.
CREATE TABLE IF NOT EXISTS roles_backup_v199 AS SELECT role_key, allowed_menus, allowed_permissions FROM roles;

-- 제품 화면의 성분 검토는 제품 조회 대신 성분 검토 조회 권한으로 연다. 제품 조회를 새로 켜기 전에 지금 쓰는 역할에 넣는다.
UPDATE roles SET allowed_permissions = '["INGREDIENT_SAFETY_VIEW"]'
WHERE (role_key IN ('ROLE_QUALITY_TEAM', 'ROLE_SALES', 'ROLE_DEVICE') OR (role_key <> 'ROLE_USER' AND allowed_menus LIKE '%"products":["%'))
  AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"INGREDIENT_SAFETY_VIEW"]'
WHERE (role_key IN ('ROLE_QUALITY_TEAM', 'ROLE_SALES', 'ROLE_DEVICE') OR (role_key <> 'ROLE_USER' AND allowed_menus LIKE '%"products":["%'))
  AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"INGREDIENT_SAFETY_VIEW"%';

-- products: VIEW 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":[]', '"products":["VIEW"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_MANUFACTURER', 'ROLE_USER') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":["', '"products":["VIEW","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_MANUFACTURER', 'ROLE_USER') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"products":["VIEW"%'
  AND allowed_menus NOT LIKE '%"products":["VIEW","VIEW"%' AND allowed_menus NOT LIKE '%"products":["VIEW","EDIT","VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"products":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_MANUFACTURER', 'ROLE_USER') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"products"%';

-- products: EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":[]', '"products":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":["', '"products":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"products":["EDIT"%'
  AND allowed_menus NOT LIKE '%"products":["VIEW","EDIT"%' AND allowed_menus NOT LIKE '%"products":["VIEW","EDIT","EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"products":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"products"%';

-- products: DELETE 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":[]', '"products":["DELETE"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":["', '"products":["DELETE","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"products":["DELETE"%'
  AND allowed_menus NOT LIKE '%"products":["VIEW","DELETE"%' AND allowed_menus NOT LIKE '%"products":["VIEW","EDIT","DELETE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"products":["DELETE"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"products"%';

-- products: EXPORT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":[]', '"products":["EXPORT"]')
WHERE role_key IN ('ROLE_MANUFACTURER', 'ROLE_DEVICE') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"products":["', '"products":["EXPORT","')
WHERE role_key IN ('ROLE_MANUFACTURER', 'ROLE_DEVICE') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"products":["EXPORT"%'
  AND allowed_menus NOT LIKE '%"products":["VIEW","EXPORT"%' AND allowed_menus NOT LIKE '%"products":["VIEW","EDIT","EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"products":["EXPORT"]}'
WHERE role_key IN ('ROLE_MANUFACTURER', 'ROLE_DEVICE') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"products"%';

-- medicalDevices: VIEW 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"medicalDevices":[]', '"medicalDevices":["VIEW"]')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_SALES', 'ROLE_MANUFACTURER', 'ROLE_USER') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"medicalDevices":["', '"medicalDevices":["VIEW","')
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_SALES', 'ROLE_MANUFACTURER', 'ROLE_USER') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"medicalDevices":["VIEW"%'
  AND allowed_menus NOT LIKE '%"medicalDevices":["VIEW","VIEW"%' AND allowed_menus NOT LIKE '%"medicalDevices":["VIEW","EDIT","VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"medicalDevices":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_SALES', 'ROLE_MANUFACTURER', 'ROLE_USER') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"medicalDevices"%';

-- medicalDevices: EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"medicalDevices":[]', '"medicalDevices":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"medicalDevices":["', '"medicalDevices":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"medicalDevices":["EDIT"%'
  AND allowed_menus NOT LIKE '%"medicalDevices":["VIEW","EDIT"%' AND allowed_menus NOT LIKE '%"medicalDevices":["VIEW","EDIT","EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"medicalDevices":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"medicalDevices"%';

-- medicalDevices: DELETE 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"medicalDevices":[]', '"medicalDevices":["DELETE"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"medicalDevices":["', '"medicalDevices":["DELETE","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"medicalDevices":["DELETE"%'
  AND allowed_menus NOT LIKE '%"medicalDevices":["VIEW","DELETE"%' AND allowed_menus NOT LIKE '%"medicalDevices":["VIEW","EDIT","DELETE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"medicalDevices":["DELETE"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"medicalDevices"%';

-- 기능 권한 PRODUCT_MASTER_MANAGE 추가
UPDATE roles SET allowed_permissions = '["PRODUCT_MASTER_MANAGE"]'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"PRODUCT_MASTER_MANAGE"]'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"PRODUCT_MASTER_MANAGE"%';

-- 기능 권한 VIEW_CHANGE_HISTORY 추가
UPDATE roles SET allowed_permissions = '["VIEW_CHANGE_HISTORY"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_SALES', 'ROLE_MANUFACTURER', 'ROLE_USER', 'ROLE_DEVICE') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"VIEW_CHANGE_HISTORY"]'
WHERE role_key IN ('ROLE_RESPONSIBLE_SALES', 'ROLE_QUALITY', 'ROLE_QUALITY_TEAM', 'ROLE_SALES', 'ROLE_MANUFACTURER', 'ROLE_USER', 'ROLE_DEVICE') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"VIEW_CHANGE_HISTORY"%';

-- 기능 권한 PRODUCT_PACKAGING_VIEW 추가
UPDATE roles SET allowed_permissions = '["PRODUCT_PACKAGING_VIEW"]'
WHERE role_key IN ('ROLE_USER') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"PRODUCT_PACKAGING_VIEW"]'
WHERE role_key IN ('ROLE_USER') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"PRODUCT_PACKAGING_VIEW"%';

-- 업체명은 지금 모든 계정이 보므로 기존 역할 전부에 넣고, 이후 권한 화면에서 끈다.

-- 기능 권한 PRODUCT_VENDOR_VIEW 추가
UPDATE roles SET allowed_permissions = '["PRODUCT_VENDOR_VIEW"]'
WHERE (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"PRODUCT_VENDOR_VIEW"]'
WHERE TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"PRODUCT_VENDOR_VIEW"%';

-- manufacturers: EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturers":[]', '"manufacturers":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturers":["', '"manufacturers":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturers":["EDIT"%'
  AND allowed_menus NOT LIKE '%"manufacturers":["VIEW","EDIT"%' AND allowed_menus NOT LIKE '%"manufacturers":["VIEW","EDIT","EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturers":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturers"%';

-- manufacturerCategories: EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerCategories":[]', '"manufacturerCategories":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerCategories":["', '"manufacturerCategories":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerCategories":["EDIT"%'
  AND allowed_menus NOT LIKE '%"manufacturerCategories":["VIEW","EDIT"%' AND allowed_menus NOT LIKE '%"manufacturerCategories":["VIEW","EDIT","EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerCategories":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerCategories"%';

-- manufacturerCategories: DELETE 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerCategories":[]', '"manufacturerCategories":["DELETE"]')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerCategories":["', '"manufacturerCategories":["DELETE","')
WHERE role_key IN ('ROLE_QUALITY') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerCategories":["DELETE"%'
  AND allowed_menus NOT LIKE '%"manufacturerCategories":["VIEW","DELETE"%' AND allowed_menus NOT LIKE '%"manufacturerCategories":["VIEW","EDIT","DELETE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerCategories":["DELETE"]}'
WHERE role_key IN ('ROLE_QUALITY') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerCategories"%';

-- manufacturerAudits: VIEW 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":[]', '"manufacturerAudits":["VIEW"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":["', '"manufacturerAudits":["VIEW","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW"%'
  AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","VIEW"%' AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","EDIT","VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAudits":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits"%';

-- manufacturerAudits: EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":[]', '"manufacturerAudits":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":["', '"manufacturerAudits":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits":["EDIT"%'
  AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","EDIT"%' AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","EDIT","EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAudits":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits"%';

-- manufacturerAudits: DELETE 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":[]', '"manufacturerAudits":["DELETE"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":["', '"manufacturerAudits":["DELETE","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits":["DELETE"%'
  AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","DELETE"%' AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","EDIT","DELETE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAudits":["DELETE"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits"%';

-- manufacturerAudits: EXPORT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":[]', '"manufacturerAudits":["EXPORT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAudits":["', '"manufacturerAudits":["EXPORT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits":["EXPORT"%'
  AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","EXPORT"%' AND allowed_menus NOT LIKE '%"manufacturerAudits":["VIEW","EDIT","EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAudits":["EXPORT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAudits"%';

-- manufacturerAuditItems: VIEW 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":[]', '"manufacturerAuditItems":["VIEW"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":["', '"manufacturerAuditItems":["VIEW","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["VIEW"%'
  AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["VIEW","VIEW"%' AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["VIEW","EDIT","VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAuditItems":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAuditItems"%';

-- manufacturerAuditItems: EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":[]', '"manufacturerAuditItems":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":["', '"manufacturerAuditItems":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["EDIT"%'
  AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["VIEW","EDIT"%' AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["VIEW","EDIT","EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAuditItems":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAuditItems"%';

-- manufacturerAuditItems: DELETE 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":[]', '"manufacturerAuditItems":["DELETE"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturerAuditItems":["', '"manufacturerAuditItems":["DELETE","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["DELETE"%'
  AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["VIEW","DELETE"%' AND allowed_menus NOT LIKE '%"manufacturerAuditItems":["VIEW","EDIT","DELETE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"manufacturerAuditItems":["DELETE"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"manufacturerAuditItems"%';

-- qualityPhotoAudit: VIEW 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":[]', '"qualityPhotoAudit":["VIEW"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["', '"qualityPhotoAudit":["VIEW","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW"%'
  AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","VIEW"%' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","EDIT","VIEW"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityPhotoAudit":["VIEW"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit"%';

-- qualityPhotoAudit: EDIT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":[]', '"qualityPhotoAudit":["EDIT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["', '"qualityPhotoAudit":["EDIT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["EDIT"%'
  AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","EDIT"%' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","EDIT","EDIT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityPhotoAudit":["EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit"%';

-- qualityPhotoAudit: DELETE 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":[]', '"qualityPhotoAudit":["DELETE"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["', '"qualityPhotoAudit":["DELETE","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["DELETE"%'
  AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","DELETE"%' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","EDIT","DELETE"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityPhotoAudit":["DELETE"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit"%';

-- qualityPhotoAudit: SEND_MAIL 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":[]', '"qualityPhotoAudit":["SEND_MAIL"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["', '"qualityPhotoAudit":["SEND_MAIL","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["SEND_MAIL"%'
  AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","SEND_MAIL"%' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","EDIT","SEND_MAIL"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityPhotoAudit":["SEND_MAIL"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit"%';

-- qualityPhotoAudit: EXPORT 추가
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":[]', '"qualityPhotoAudit":["EXPORT"]')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["', '"qualityPhotoAudit":["EXPORT","')
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND allowed_menus LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["EXPORT"%'
  AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","EXPORT"%' AND allowed_menus NOT LIKE '%"qualityPhotoAudit":["VIEW","EDIT","EXPORT"%';
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1) || ',"qualityPhotoAudit":["EXPORT"]}'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_menus) LIKE '{%_}' AND allowed_menus NOT LIKE '%"qualityPhotoAudit"%';

-- 기능 권한 AUDIT_DISCLOSE_MANAGE 추가
UPDATE roles SET allowed_permissions = '["AUDIT_DISCLOSE_MANAGE"]'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND (allowed_permissions IS NULL OR TRIM(allowed_permissions) IN ('', '[]'));
UPDATE roles SET allowed_permissions = SUBSTRING(TRIM(allowed_permissions), 1, LENGTH(TRIM(allowed_permissions)) - 1) || ',"AUDIT_DISCLOSE_MANAGE"]'
WHERE role_key IN ('ROLE_QUALITY_TEAM') AND TRIM(allowed_permissions) LIKE '[%_]' AND allowed_permissions NOT LIKE '%"AUDIT_DISCLOSE_MANAGE"%';

-- 승인표에 따라 기본값 그대로인 역할에서 칸을 뺀다: 영업의 감리 내려받기, 제조사의 감리 등록·수정, 책임판매의 제조사 삭제.
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["EXPORT"]', '"qualityPhotoAudit":[]')
WHERE role_key = 'ROLE_SALES';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"qualityPhotoAudit":["EXPORT","VIEW","EDIT"]', '"qualityPhotoAudit":["EXPORT","VIEW"]')
WHERE role_key = 'ROLE_MANUFACTURER';
UPDATE roles SET allowed_menus = REPLACE(allowed_menus, '"manufacturers":["VIEW","EDIT","DELETE"]', '"manufacturers":["VIEW","EDIT"]')
WHERE role_key = 'ROLE_RESPONSIBLE_SALES';
