-- V180: 기동 시 런타임 시딩하던 기준 데이터를 Flyway로 이관 (보완계획 2-1).
-- 없는 행만 추가하고, 이미 있는 값은 바꾸지 않는다. PostgreSQL / H2(MODE=PostgreSQL) 공통 문법.
-- 결재 양식·부서장은 users 참조가 필요해 SystemInitializationService 에 남는다.

-- 1. 역할: 없으면 추가, 메뉴/세부 권한이 비어 있을 때만 기본값
INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions)
SELECT 'ROLE_ADMIN', '시스템 관리자', '전체 시스템 관리 권한', TRUE, '{"dashboard":["VIEW"],"users":["VIEW","EDIT","DELETE"],"logs":["VIEW"],"roles":["VIEW","EDIT","DELETE"],"brands":["VIEW","EDIT","DELETE"],"manufacturers":["VIEW","EDIT","DELETE"],"salesChannels":["VIEW","EDIT","DELETE"],"products":["VIEW","EDIT","DELETE"],"bomMaster":["VIEW","EDIT","DELETE"],"bomCategories":["VIEW","EDIT","DELETE"],"packagingTemplates":["VIEW","EDIT","DELETE"],"quality":["VIEW","EDIT","DELETE"],"releaseRecord":["VIEW","EDIT","DELETE"],"claims":["VIEW","EDIT","DELETE"],"claimDashboard":["VIEW"],"ingredientCompliance":["VIEW","EDIT","DELETE"],"qualityPhotoAudit":["VIEW","EDIT","DELETE"],"announcements":["VIEW","EDIT","DELETE"],"announcementCategories":["VIEW","EDIT","DELETE"],"notifications":["VIEW","EDIT","DELETE"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}', '["AUDIT_DISCLOSE_MANAGE","PRODUCT_DISCLOSE_MANAGE","PRODUCT_MASTER_MANAGE","DASHBOARD_QUALITY_VIEW","DASHBOARD_SALES_VIEW","SENSITIVE_DATA_VIEW","PRODUCT_PACKAGING_VIEW","INGREDIENT_SAFETY_VIEW","ANNOUNCEMENT_ALL_VIEW"]'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_key = 'ROLE_ADMIN');
UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), '{"dashboard":["VIEW"],"users":["VIEW","EDIT","DELETE"],"logs":["VIEW"],"roles":["VIEW","EDIT","DELETE"],"brands":["VIEW","EDIT","DELETE"],"manufacturers":["VIEW","EDIT","DELETE"],"salesChannels":["VIEW","EDIT","DELETE"],"products":["VIEW","EDIT","DELETE"],"bomMaster":["VIEW","EDIT","DELETE"],"bomCategories":["VIEW","EDIT","DELETE"],"packagingTemplates":["VIEW","EDIT","DELETE"],"quality":["VIEW","EDIT","DELETE"],"releaseRecord":["VIEW","EDIT","DELETE"],"claims":["VIEW","EDIT","DELETE"],"claimDashboard":["VIEW"],"ingredientCompliance":["VIEW","EDIT","DELETE"],"qualityPhotoAudit":["VIEW","EDIT","DELETE"],"announcements":["VIEW","EDIT","DELETE"],"announcementCategories":["VIEW","EDIT","DELETE"],"notifications":["VIEW","EDIT","DELETE"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}'),
    allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), '["AUDIT_DISCLOSE_MANAGE","PRODUCT_DISCLOSE_MANAGE","PRODUCT_MASTER_MANAGE","DASHBOARD_QUALITY_VIEW","DASHBOARD_SALES_VIEW","SENSITIVE_DATA_VIEW","PRODUCT_PACKAGING_VIEW","INGREDIENT_SAFETY_VIEW","ANNOUNCEMENT_ALL_VIEW"]')
WHERE role_key = 'ROLE_ADMIN'
  AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '');

INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions)
SELECT 'ROLE_RESPONSIBLE_SALES', '화장품책임판매관리자', '영업 및 사용자 관리 권한', TRUE, '{"dashboard":["VIEW"],"users":["VIEW","EDIT","DELETE"],"brands":["VIEW","EDIT","DELETE"],"manufacturers":["VIEW","EDIT","DELETE"],"salesChannels":["VIEW","EDIT","DELETE"],"products":["VIEW","EDIT","DELETE"],"quality":["VIEW","EDIT","DELETE"],"releaseRecord":["VIEW","EDIT","DELETE"],"claims":["VIEW","EDIT","DELETE"],"claimDashboard":["VIEW"],"qualityPhotoAudit":["VIEW","EDIT","DELETE"],"announcements":["VIEW","EDIT","DELETE"],"announcementCategories":["VIEW","EDIT","DELETE"],"notifications":["VIEW","EDIT","DELETE"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"],"packagingTemplates":["VIEW","EDIT"],"spaceRatioCalculator":["VIEW","EDIT"],"outboxCalculator":["VIEW","EDIT"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}', '["PRODUCT_MASTER_MANAGE","DASHBOARD_SALES_VIEW","PRODUCT_PACKAGING_VIEW","INGREDIENT_SAFETY_VIEW","ANNOUNCEMENT_ALL_VIEW"]'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_key = 'ROLE_RESPONSIBLE_SALES');
UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), '{"dashboard":["VIEW"],"users":["VIEW","EDIT","DELETE"],"brands":["VIEW","EDIT","DELETE"],"manufacturers":["VIEW","EDIT","DELETE"],"salesChannels":["VIEW","EDIT","DELETE"],"products":["VIEW","EDIT","DELETE"],"quality":["VIEW","EDIT","DELETE"],"releaseRecord":["VIEW","EDIT","DELETE"],"claims":["VIEW","EDIT","DELETE"],"claimDashboard":["VIEW"],"qualityPhotoAudit":["VIEW","EDIT","DELETE"],"announcements":["VIEW","EDIT","DELETE"],"announcementCategories":["VIEW","EDIT","DELETE"],"notifications":["VIEW","EDIT","DELETE"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"],"packagingTemplates":["VIEW","EDIT"],"spaceRatioCalculator":["VIEW","EDIT"],"outboxCalculator":["VIEW","EDIT"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}'),
    allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), '["PRODUCT_MASTER_MANAGE","DASHBOARD_SALES_VIEW","PRODUCT_PACKAGING_VIEW","INGREDIENT_SAFETY_VIEW","ANNOUNCEMENT_ALL_VIEW"]')
WHERE role_key = 'ROLE_RESPONSIBLE_SALES'
  AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '');

INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions)
SELECT 'ROLE_QUALITY', '품질 담당자', '입고 검사 및 판정 권한', TRUE, '{"dashboard":["VIEW"],"products":["VIEW"],"quality":["VIEW","EDIT","DELETE"],"releaseRecord":["VIEW","EDIT","DELETE"],"claims":["VIEW","EDIT","DELETE"],"claimDashboard":["VIEW"],"ingredientCompliance":["VIEW","EDIT","DELETE"],"qualityPhotoAudit":["VIEW","EDIT","DELETE"],"announcements":["VIEW"],"announcementCategories":["VIEW"],"notifications":["VIEW","EDIT","DELETE"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}', '["AUDIT_DISCLOSE_MANAGE","PRODUCT_DISCLOSE_MANAGE","PRODUCT_MASTER_MANAGE","DASHBOARD_QUALITY_VIEW","SENSITIVE_DATA_VIEW","PRODUCT_PACKAGING_VIEW","INGREDIENT_SAFETY_VIEW","ANNOUNCEMENT_ALL_VIEW"]'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_key = 'ROLE_QUALITY');
UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), '{"dashboard":["VIEW"],"products":["VIEW"],"quality":["VIEW","EDIT","DELETE"],"releaseRecord":["VIEW","EDIT","DELETE"],"claims":["VIEW","EDIT","DELETE"],"claimDashboard":["VIEW"],"ingredientCompliance":["VIEW","EDIT","DELETE"],"qualityPhotoAudit":["VIEW","EDIT","DELETE"],"announcements":["VIEW"],"announcementCategories":["VIEW"],"notifications":["VIEW","EDIT","DELETE"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}'),
    allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), '["AUDIT_DISCLOSE_MANAGE","PRODUCT_DISCLOSE_MANAGE","PRODUCT_MASTER_MANAGE","DASHBOARD_QUALITY_VIEW","SENSITIVE_DATA_VIEW","PRODUCT_PACKAGING_VIEW","INGREDIENT_SAFETY_VIEW","ANNOUNCEMENT_ALL_VIEW"]')
WHERE role_key = 'ROLE_QUALITY'
  AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '');

INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions)
SELECT 'ROLE_SALES', '영업담당자', '데이터 조회 전용', TRUE, '{"dashboard":["VIEW"],"products":["VIEW"],"quality":["VIEW"],"claims":["VIEW"],"claimDashboard":["VIEW"],"announcements":["VIEW"],"notifications":["VIEW"]}', '["DASHBOARD_SALES_VIEW"]'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_key = 'ROLE_SALES');
UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), '{"dashboard":["VIEW"],"products":["VIEW"],"quality":["VIEW"],"claims":["VIEW"],"claimDashboard":["VIEW"],"announcements":["VIEW"],"notifications":["VIEW"]}'),
    allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), '["DASHBOARD_SALES_VIEW"]')
WHERE role_key = 'ROLE_SALES'
  AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '');

INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions)
SELECT 'ROLE_MANUFACTURER', '제조사 담당자', '제조사 데이터 입력 권한', TRUE, '{"dashboard":["VIEW"],"quality":["VIEW","EDIT"],"claims":["VIEW"],"qualityPhotoAudit":["VIEW","EDIT"],"announcements":["VIEW"],"notifications":["VIEW","EDIT","DELETE"]}', '[]'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_key = 'ROLE_MANUFACTURER');
UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), '{"dashboard":["VIEW"],"quality":["VIEW","EDIT"],"claims":["VIEW"],"qualityPhotoAudit":["VIEW","EDIT"],"announcements":["VIEW"],"notifications":["VIEW","EDIT","DELETE"]}'),
    allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), '[]')
WHERE role_key = 'ROLE_MANUFACTURER'
  AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '');

INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions)
SELECT 'ROLE_USER', '일반 사용자', '기본 대시보드 시청', TRUE, '{"dashboard":["VIEW"],"announcements":["VIEW"],"notifications":["VIEW"]}', '[]'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_key = 'ROLE_USER');
UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), '{"dashboard":["VIEW"],"announcements":["VIEW"],"notifications":["VIEW"]}'),
    allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), '[]')
WHERE role_key = 'ROLE_USER'
  AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '');

INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions)
SELECT 'ROLE_DEVICE', '디바이스 담당자', '의료기기 QMS 및 설계/생산 검증 전담 권한', TRUE, '{"dashboard":["VIEW"],"products":["VIEW"],"announcements":["VIEW"],"notifications":["VIEW","EDIT","DELETE"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}', '["DASHBOARD_QUALITY_VIEW","PRODUCT_PACKAGING_VIEW","ANNOUNCEMENT_ALL_VIEW"]'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_key = 'ROLE_DEVICE');
UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), '{"dashboard":["VIEW"],"products":["VIEW"],"announcements":["VIEW"],"notifications":["VIEW","EDIT","DELETE"],"medicalDevices":["VIEW","EDIT","DELETE"],"sopManual":["VIEW","EDIT","DELETE"],"regulatoryGuide":["VIEW","EDIT","DELETE"],"controlledDocuments":["VIEW","EDIT","DELETE"],"trainingManagement":["VIEW","EDIT","DELETE"],"riskManagement":["VIEW","EDIT","DELETE"],"designControls":["VIEW","EDIT","DELETE"],"changeControl":["VIEW","EDIT","DELETE"],"supplierManagement":["VIEW","EDIT","DELETE"],"traceabilityManagement":["VIEW","EDIT","DELETE"],"ncrManagement":["VIEW","EDIT","DELETE"],"complaintSafetyManagement":["VIEW","EDIT","DELETE"],"capaManagement":["VIEW","EDIT","DELETE"],"vigilanceRecallManagement":["VIEW","EDIT","DELETE"],"facilityManagement":["VIEW","EDIT","DELETE"],"internalAuditManagement":["VIEW","EDIT","DELETE"],"officialRecords":["VIEW","EDIT","DELETE"],"csvValidation":["VIEW","EDIT","DELETE"]}'),
    allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), '["DASHBOARD_QUALITY_VIEW","PRODUCT_PACKAGING_VIEW","ANNOUNCEMENT_ALL_VIEW"]')
WHERE role_key = 'ROLE_DEVICE'
  AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '');

-- 2. 대시보드 레이아웃
INSERT INTO dashboard_layouts (name, widget_config, created_at, updated_at)
SELECT '관리자 기본', '["WIDGET_ANNOUNCEMENTS","WIDGET_NEW_PRODUCTS","WIDGET_PENDING_USERS","WIDGET_AUDIT_LOGS","WIDGET_QUALITY_INBOUNDS","WIDGET_PENDING_DIMENSIONS","WIDGET_CONFIRMED_DIMENSIONS","WIDGET_RECENT_CLAIMS","WIDGET_MFR_COMPLETED_CLAIMS","WIDGET_AUDIT_REVIEW","WIDGET_AUDIT_PROGRESS"]', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dashboard_layouts WHERE name = '관리자 기본');
UPDATE roles SET dashboard_layout_id = (SELECT id FROM dashboard_layouts WHERE name = '관리자 기본')
WHERE role_key = 'ROLE_ADMIN' AND dashboard_layout_id IS NULL;
INSERT INTO dashboard_layouts (name, widget_config, created_at, updated_at)
SELECT '품질팀 기본', '["WIDGET_ANNOUNCEMENTS","WIDGET_NEW_PRODUCTS","WIDGET_QUALITY_INBOUNDS","WIDGET_PENDING_DIMENSIONS","WIDGET_CONFIRMED_DIMENSIONS","WIDGET_RECENT_CLAIMS","WIDGET_AUDIT_REVIEW","WIDGET_AUDIT_PROGRESS"]', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dashboard_layouts WHERE name = '품질팀 기본');
UPDATE roles SET dashboard_layout_id = (SELECT id FROM dashboard_layouts WHERE name = '품질팀 기본')
WHERE role_key = 'ROLE_QUALITY' AND dashboard_layout_id IS NULL;
INSERT INTO dashboard_layouts (name, widget_config, created_at, updated_at)
SELECT '영업팀 기본', '["WIDGET_ANNOUNCEMENTS","WIDGET_NEW_PRODUCTS","WIDGET_CONFIRMED_DIMENSIONS","WIDGET_RECENT_CLAIMS","WIDGET_MFR_COMPLETED_CLAIMS"]', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dashboard_layouts WHERE name = '영업팀 기본');
UPDATE roles SET dashboard_layout_id = (SELECT id FROM dashboard_layouts WHERE name = '영업팀 기본')
WHERE role_key = 'ROLE_SALES' AND dashboard_layout_id IS NULL;
INSERT INTO dashboard_layouts (name, widget_config, created_at, updated_at)
SELECT '제조사 기본', '["WIDGET_ANNOUNCEMENTS","WIDGET_QUALITY_INBOUNDS","WIDGET_RECENT_CLAIMS","WIDGET_AUDIT_PROGRESS"]', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dashboard_layouts WHERE name = '제조사 기본');
UPDATE roles SET dashboard_layout_id = (SELECT id FROM dashboard_layouts WHERE name = '제조사 기본')
WHERE role_key = 'ROLE_MANUFACTURER' AND dashboard_layout_id IS NULL;

-- 3. 부서: 더파운더즈와 등록된 제조사별 표준 부서
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'SALES', '영업팀', 1, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'SALES');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'PROD_MGMT', '생산관리팀', 2, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'PROD_MGMT');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'QC', '품질관리(QC)팀', 3, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'QC');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'PURCHASE', '구매/SCM팀', 4, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'PURCHASE');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'RND', '연구개발(R&D)팀', 5, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'RND');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'MGMT', '경영지원팀', 6, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'MGMT');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'ADMIN_MGMT', '관리팀', 7, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'ADMIN_MGMT');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'QA', 'QA팀', 8, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'QA');
INSERT INTO departments (company_name, code, name, display_order, is_active, created_at)
SELECT c.company_name, 'QUALITY', '품질팀', 9, TRUE, CURRENT_TIMESTAMP
FROM (SELECT '더파운더즈' AS company_name
      UNION SELECT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) <> '' AND LENGTH(name) <= 100) c
WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_name = c.company_name AND d.code = 'QUALITY');

-- 4. 결재 문서유형
INSERT INTO approval_doc_types (code, name, source_table, is_active, created_at)
SELECT 'CLAIM_REPORT', '클레임 대책보고서', 'claims', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM approval_doc_types WHERE code = 'CLAIM_REPORT');
INSERT INTO approval_doc_types (code, name, source_table, is_active, created_at)
SELECT 'MARKET_RELEASE', '출하 승인서', 'market_release_records', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM approval_doc_types WHERE code = 'MARKET_RELEASE');
INSERT INTO approval_doc_types (code, name, source_table, is_active, created_at)
SELECT 'GENERAL', '일반 결재 기안서', 'approval_documents', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM approval_doc_types WHERE code = 'GENERAL');

-- 5. 제조사 구분
INSERT INTO manufacturer_categories (name, is_active, created_at)
SELECT '화장품', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM manufacturer_categories WHERE name = '화장품');
INSERT INTO manufacturer_categories (name, is_active, created_at)
SELECT '공산품', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM manufacturer_categories WHERE name = '공산품');
INSERT INTO manufacturer_categories (name, is_active, created_at)
SELECT '부자재(용기)', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM manufacturer_categories WHERE name = '부자재(용기)');
INSERT INTO manufacturer_categories (name, is_active, created_at)
SELECT '사료', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM manufacturer_categories WHERE name = '사료');
INSERT INTO manufacturer_categories (name, is_active, created_at)
SELECT '동물용 의약외품', TRUE, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM manufacturer_categories WHERE name = '동물용 의약외품');

-- 6. 메일 분류 / 템플릿
INSERT INTO mail_categories (category_code, category_name, available_variables, deleted, created_at, updated_at)
SELECT 'CLAIM', '클레임 관리', 'claimNumber:클레임 문서번호, productName:제품명, itemCode:품목코드, lotNumber:로트번호, occurrenceQty:접수수량, claimContent:클레임 내용, claimPhotos:클레임 사진들, claimLink:상세 보기 링크', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM mail_categories WHERE category_code = 'CLAIM');
INSERT INTO mail_categories (category_code, category_name, available_variables, deleted, created_at, updated_at)
SELECT 'PRODUCTION_AUDIT', '신제품 생산감리', 'itemCode:품목코드, productName:제품명, productionAuditLink:생산감리 링크', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM mail_categories WHERE category_code = 'PRODUCTION_AUDIT');
INSERT INTO mail_templates (template_code, template_name, subject, body, category, active, deleted, created_at, updated_at, max_history_count, auto_reminder_enabled, reminder_interval_days, max_reminder_count)
SELECT 'CLAIM_DEFAULT', '기본 클레임 안내 메일', '' || '$' || '{productName} 클레임 접수_' || '$' || '{replyDeadline}까지 회신', '<p>안녕하세요, 제조사 담당자님.</p><p>아래와 같이 클레임이 접수되었습니다. 확인 후 원인 분석 및 재발 방지 대책 회신을 부탁드립니다.</p><ul><li><strong>클레임번호:</strong> ' || '$' || '{claimNumber}</li><li><strong>품목코드:</strong> ' || '$' || '{itemCode}</li><li><strong>제품명:</strong> ' || '$' || '{productName}</li><li><strong>LOT번호:</strong> ' || '$' || '{lotNumber}</li><li><strong>발생수량:</strong> ' || '$' || '{occurrenceQty}</li><li><strong>클레임 내용:</strong> ' || '$' || '{claimContent}</li></ul><p>QMS 시스템에 접속하여 상세 내역을 확인해 주시기 바랍니다.</p><div style="text-align: center;">' || '$' || '{claimLink}</div><p>감사합니다.</p>', 'CLAIM', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 20, FALSE, 3, 2
WHERE NOT EXISTS (SELECT 1 FROM mail_templates WHERE template_code = 'CLAIM_DEFAULT');
INSERT INTO mail_templates (template_code, template_name, subject, body, category, active, deleted, created_at, updated_at, max_history_count, auto_reminder_enabled, reminder_interval_days, max_reminder_count)
SELECT 'AUDIT_DEFAULT', '기본 생산감리 사진 등록 요청 메일', '[QMS 알림] 신제품 생산감리 사진 등록 요청 (' || '$' || '{productName})', '<html>' || CHR(10) || '<body style="font-family: ''Malgun Gothic'', sans-serif; line-height: 1.6; color: #333;">' || CHR(10) || '  <div style="max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);">' || CHR(10) || '    <h2 style="color: #0f172a; border-bottom: 2px solid #cbd5e1; padding-bottom: 10px;">통합 품질 관리 시스템 (QMS)</h2>' || CHR(10) || '    <p>안녕하세요, 귀사에 <b>신제품 생산감리 사진 등록</b>이 요청되었습니다.</p>' || CHR(10) || '    <div style="background-color: #f8fafc; padding: 15px; border-radius: 8px; margin: 20px 0;">' || CHR(10) || '      <ul style="margin: 0; padding-left: 20px; color: #475569;">' || CHR(10) || '        <li style="margin-bottom: 8px;"><b>품목코드:</b> ' || '$' || '{itemCode}</li>' || CHR(10) || '        <li style="margin-bottom: 8px;"><b>제품명:</b> ' || '$' || '{productName}</li>' || CHR(10) || '      </ul>' || CHR(10) || '    </div>' || CHR(10) || '    <p>QMS 시스템에 접속하여 해당 제품에 대한 용기, 단상자, 적재 사진을 업로드해 주시기 바랍니다.</p>' || CHR(10) || '    <div style="text-align: center; margin: 30px 0;">' || CHR(10) || '      ' || '$' || '{productionAuditLink}' || CHR(10) || '    </div>' || CHR(10) || '    <hr style="border: none; border-top: 1px solid #cbd5e1; margin: 20px 0;" />' || CHR(10) || '    <p style="font-size: 12px; color: #94a3b8; text-align: center;">본 메일은 QMS 시스템에서 자동으로 발송된 메일입니다.</p>' || CHR(10) || '  </div>' || CHR(10) || '</body>' || CHR(10) || '</html>', 'PRODUCTION_AUDIT', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 20, FALSE, 3, 2
WHERE NOT EXISTS (SELECT 1 FROM mail_templates WHERE template_code = 'AUDIT_DEFAULT');

-- 7. 채널 특이사항 분류
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'INBOX_USAGE', '인박스 사용 규정', 1, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'INBOX_USAGE');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'ETC', '기타 특이사항', 10, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'ETC');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'OUTBOX_VOID_FILL', '아웃박스 완충재/빈공간 처리', 2, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'OUTBOX_VOID_FILL');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'EXPIRY_MARKING', '사용기한 착인/압인 기준', 3, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'EXPIRY_MARKING');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'LABEL_CARD_MARKING', '현품표 표기 규정', 4, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'LABEL_CARD_MARKING');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'PACKAGE_LANGUAGE', '패키지 언어/표기 규정', 5, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'PACKAGE_LANGUAGE');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'GIFT_SET_LOT_MARKING', '기획세트 로트 착인 규정', 6, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'GIFT_SET_LOT_MARKING');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'CHANNEL_STICKER', '채널 스티커 부착 규정', 7, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'CHANNEL_STICKER');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'BARCODE_ATTACHMENT', '인박스 바코드 부착 규정', 8, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'BARCODE_ATTACHMENT');
INSERT INTO channel_note_categories (category_key, category_label, display_order, is_active, created_at, updated_at)
SELECT 'OUTBOX_BARCODE_REQ', '아웃박스 바코드 부착 규정', 9, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM channel_note_categories WHERE category_key = 'OUTBOX_BARCODE_REQ');

-- 8. 채널 특이사항 내용.
-- 특이사항이 하나도 없는 채널, 또는 통짜 원문이 마이그레이션 원본 그대로인(이관 전) 채널만 채운다.
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor) n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '일반(GENERAL)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id))
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'INBOX_USAGE', '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지', 'SYSTEM_INIT'
      UNION ALL SELECT 'OUTBOX_VOID_FILL', '아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요 (부직포, 발포지, 폐지, 신문지 등 사용 금지)', 'SYSTEM_INIT'
      UNION ALL SELECT 'EXPIRY_MARKING', '사용기한 착인 또는 압인 시 ''EXP YYYYMMDD까지'' 기재', 'SYSTEM_INIT'
      UNION ALL SELECT 'LABEL_CARD_MARKING', '인박스 현품표 사용 시 ''바코드'' 미기재 필수', 'SYSTEM_INIT') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '올리브영/역직구(OY/US)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요\n인박스 현품표 사용 시 바코드 미기재 필수')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '올리브영/역직구(OY/US)' AND special_notes = '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요\n인박스 현품표 사용 시 바코드 미기재 필수';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'CHANNEL_STICKER', 'AMZ바코드(X바코드) 확인 필수', 'MIGRATION') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '유럽/아마존(EU/AMZ)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = 'AMZ바코드(X바코드) 확인 필수')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '유럽/아마존(EU/AMZ)' AND special_notes = 'AMZ바코드(X바코드) 확인 필수';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'ETC', '미국생산 시 수출용 목재 팔렛트 (GMA훈증 필수)로 변경 요망', 'MIGRATION') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '미국/OTC(OTC)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '미국생산 시 수출용 목재 팔렛트 (GMA훈증 필수)로 변경 요망')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '미국/OTC(OTC)' AND special_notes = '미국생산 시 수출용 목재 팔렛트 (GMA훈증 필수)로 변경 요망';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'ETC', '신설 예정 — 규칙 미확정, 사양서 작성 시 수동 확인 필요', 'MIGRATION') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '할랄(HALAL)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '신설 예정 — 규칙 미확정, 사양서 작성 시 수동 확인 필요')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '할랄(HALAL)' AND special_notes = '신설 예정 — 규칙 미확정, 사양서 작성 시 수동 확인 필요';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'INBOX_USAGE', '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지', 'SYSTEM_INIT'
      UNION ALL SELECT 'OUTBOX_VOID_FILL', '아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요 (부직포, 발포지, 폐지, 신문지 등 사용 금지)', 'SYSTEM_INIT'
      UNION ALL SELECT 'EXPIRY_MARKING', '사용기한 착인 또는 압인 시 ''EXP YYYYMMDD까지'' 기재', 'SYSTEM_INIT'
      UNION ALL SELECT 'LABEL_CARD_MARKING', '인박스 현품표 사용 시 ''바코드'' 미기재 필수', 'SYSTEM_INIT') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '올리브영(OY)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요(부직포·발포지·폐지·신문지 사용 금지)\n인박스 현품표 사용 시 바코드 미기재 필수')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '올리브영(OY)' AND special_notes = '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요(부직포·발포지·폐지·신문지 사용 금지)\n인박스 현품표 사용 시 바코드 미기재 필수';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'OUTBOX_BARCODE_REQ', '아웃박스 바코드 부착 필수', 'SYSTEM_INIT'
      UNION ALL SELECT 'OUTBOX_VOID_FILL', '용기 및 단상자에 군마트용 문구 기재 확인 필수\n아웃박스 바코드 별도 운영 - 반드시 확인 후 아웃박스 현품표에 아웃박스 바코드 기재 필요', 'MIGRATION') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '군마트(PX)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '용기 및 단상자에 군마트용 문구 기재 확인 필수\n아웃박스 바코드 별도 운영 - 반드시 확인 후 아웃박스 현품표에 아웃박스 바코드 기재 필요')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '군마트(PX)' AND special_notes = '용기 및 단상자에 군마트용 문구 기재 확인 필수\n아웃박스 바코드 별도 운영 - 반드시 확인 후 아웃박스 현품표에 아웃박스 바코드 기재 필요';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'EXPIRY_MARKING', '7매 마스크 품목에 한해 제조번호만 압인하며, 사용기한 압인 금지', 'MIGRATION') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '일본/온라인(JP/ON)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '7매 마스크 품목에 한해 제조번호만 압인하며, 사용기한 압인 금지')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '일본/온라인(JP/ON)' AND special_notes = '7매 마스크 품목에 한해 제조번호만 압인하며, 사용기한 압인 금지';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'INBOX_USAGE', '인박스(+현품표) 필수', 'SYSTEM_INIT'
      UNION ALL SELECT 'EXPIRY_MARKING', '전 품목 사용기한 착인 또는 압인 금지, 제조번호만 착인 또는 압인', 'SYSTEM_INIT'
      UNION ALL SELECT 'LABEL_CARD_MARKING', '인박스, 아웃박스, 팔레트 현품표에 사용기한 기재 금지', 'SYSTEM_INIT'
      UNION ALL SELECT 'PACKAGE_LANGUAGE', '일문 패키지', 'SYSTEM_INIT'
      UNION ALL SELECT 'GIFT_SET_LOT_MARKING', '기획세트의 경우, 모든 구성품의 로트 착인하며, 인박스, 아웃박스, 팔레트 현품표에도 모든 구성품의 로트 착인', 'SYSTEM_INIT') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '일본/오프라인(JP/OFF)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '전 품목 사용기한 착인 또는 압인 금지, 제조번호만 착인 또는 압인\n일문 패키지\n인박스, 아웃박스, 팔레트 현품표에 사용기한 기재 금지\n인박스(+현품표) 필수\n기획세트의 경우 모든 구성품의 로트 착인하며, 인박스·아웃박스·팔레트 현품표에도 모든 구성품의 로트 착인')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '일본/오프라인(JP/OFF)' AND special_notes = '전 품목 사용기한 착인 또는 압인 금지, 제조번호만 착인 또는 압인\n일문 패키지\n인박스, 아웃박스, 팔레트 현품표에 사용기한 기재 금지\n인박스(+현품표) 필수\n기획세트의 경우 모든 구성품의 로트 착인하며, 인박스·아웃박스·팔레트 현품표에도 모든 구성품의 로트 착인';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'PACKAGE_LANGUAGE', '일문 패키지 + AMZ바코드(X바코드)\n7매 마스크 품목의 경우 지퍼백 포장 시 주의사항 문구 표시 필수: ※ご注意ください※\nこのビニール袋には、7枚入りマスクパック가 [7袋]入っています。\n出荷時は[1袋ずつ]取り出して出荷してください。 (7매와 1매입 글자 굵게 표시)', 'MIGRATION') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '일본/아마존(JP/AMZ)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = '일문 패키지 + AMZ바코드(X바코드)\n7매 마스크 품목의 경우 지퍼백 포장 시 주의사항 문구 표시 필수: ※ご注意ください※\nこのビニール袋には、7枚入りマスクパック가 [7袋]入っています。\n出荷時は[1袋ずつ]取り出して出荷してください。 (7매와 1매입 글자 굵게 표시)')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '일본/아마존(JP/AMZ)' AND special_notes = '일문 패키지 + AMZ바코드(X바코드)\n7매 마스크 품목의 경우 지퍼백 포장 시 주의사항 문구 표시 필수: ※ご注意ください※\nこのビニール袋には、7枚入りマスクパック가 [7袋]入っています。\n出荷時は[1袋ずつ]取り出して出荷してください。 (7매와 1매입 글자 굵게 표시)';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor) n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '글로벌(GLB)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id))
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor
      UNION ALL SELECT 'CHANNEL_STICKER', 'AMZ바코드(X바코드) 확인 필수', 'MIGRATION') n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '미국/아마존(US/AMZ)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id)
       OR sc.special_notes = 'AMZ바코드(X바코드) 확인 필수')
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);
UPDATE sales_channels SET special_notes = NULL WHERE name = '미국/아마존(US/AMZ)' AND special_notes = 'AMZ바코드(X바코드) 확인 필수';
INSERT INTO channel_special_notes (channel_id, category_id, note_content, updated_by, updated_at)
SELECT sc.id, cat.id, n.content, n.actor, CURRENT_TIMESTAMP
FROM sales_channels sc
CROSS JOIN (SELECT 'BARCODE_ATTACHMENT' AS k, '아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수' AS content, 'SYSTEM_INIT' AS actor) n
JOIN channel_note_categories cat ON cat.category_key = n.k
WHERE sc.name = '유럽(EU)'
  AND (NOT EXISTS (SELECT 1 FROM channel_special_notes x WHERE x.channel_id = sc.id))
  AND NOT EXISTS (SELECT 1 FROM channel_special_notes y WHERE y.channel_id = sc.id AND y.category_id = cat.id);

-- 9. 과거 기동 보정 1회 적용
UPDATE sales_channels SET is_deleted = FALSE WHERE is_deleted IS NULL;
INSERT INTO product_images (product_id, image_path)
SELECT p.id, p.image_path FROM products p
WHERE p.image_path IS NOT NULL AND p.image_path <> ''
  AND NOT EXISTS (SELECT 1 FROM product_images i WHERE i.product_id = p.id);
