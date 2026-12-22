-- V183: 품질 담당(ROLE_QUALITY)에 NCR·CAPA 메뉴 권한 추가 (보완계획 2-8).
-- V181 1번에서 전체 기본값을 받은 DB 에는 이미 있다. 없는 키만 추가하고, 이전에 있었던 키(관리자가 끈 것)는 추가하지 않는다.

UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1)
        || ',"ncrManagement":["VIEW","EDIT","DELETE"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"ncrManagement"%'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"ncrManagement"%')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"ncrManagement"%');

UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1)
        || ',"capaManagement":["VIEW","EDIT","DELETE"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"capaManagement"%'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"capaManagement"%')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"capaManagement"%');
