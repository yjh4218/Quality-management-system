-- V181: 품질 담당(ROLE_QUALITY) 메뉴 권한 보강 (보완계획 2-8).
-- V164 가 결재 메뉴를 먼저 넣어, "비어 있을 때만" 채우던 기본 권한이 적용되지 못했다.

-- 1. V164 기본값 그대로이고 화면에서 바꾼 이력이 없으면 품질 역할 전체 기본값
UPDATE roles SET allowed_menus = '{"dashboard":["VIEW"],"products":["VIEW"],"quality":["VIEW","EDIT","DELETE"],"releaseRecord":["VIEW","EDIT","DELETE"],"claims":["VIEW","EDIT","DELETE"],"claimDashboard":["VIEW"],"ingredientCompliance":["VIEW","EDIT","DELETE"],"qualityPhotoAudit":["VIEW","EDIT","DELETE"],"announcements":["VIEW"],"announcementCategories":["VIEW"],"notifications":["VIEW","EDIT","DELETE"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND allowed_menus = '{"dashboard":["VIEW"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"]}'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %');

-- 2. 그 밖에는 4개 모듈 중 없는 키만 추가. 이전에 있었던 키(관리자가 끈 것)는 추가하지 않는다.
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1)
        || ',"controlledDocuments":["VIEW","EDIT","DELETE"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"controlledDocuments"%'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"controlledDocuments"%')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"controlledDocuments"%');

UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1)
        || ',"trainingManagement":["VIEW","EDIT","DELETE"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"trainingManagement"%'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"trainingManagement"%')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"trainingManagement"%');

UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1)
        || ',"riskManagement":["VIEW","EDIT","DELETE"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"riskManagement"%'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"riskManagement"%')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"riskManagement"%');

UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1)
        || ',"csvValidation":["VIEW","EDIT","DELETE"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"csvValidation"%'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"csvValidation"%')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"csvValidation"%');

