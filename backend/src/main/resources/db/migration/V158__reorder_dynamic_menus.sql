-- V158: 좌측 대분류 하위 메뉴 순서 일괄 정리 (1. 대시보드 -> 2. 조회/마스터 -> 3. 그 외)
-- H2 & PostgreSQL 교차 호환 멱등성 UPDATE

-- [품목코드 관리] (PRODUCTS_ROOT): 제품코드 대시보드 -> 제품코드 마스터 -> 의료기기 품목 마스터 -> 브랜드 마스터 -> 그 외
UPDATE dynamic_menu SET menu_order = 10 WHERE menu_code = 'SYS_PRODUCT_DASHBOARD';
UPDATE dynamic_menu SET menu_order = 20 WHERE menu_code = 'SYS_PRODUCTS';
UPDATE dynamic_menu SET menu_order = 30 WHERE menu_code = 'SYS_MEDICAL_DEVICE_PRODUCTS';
UPDATE dynamic_menu SET menu_order = 40 WHERE menu_code = 'SYS_BRANDS';
UPDATE dynamic_menu SET menu_order = 50 WHERE menu_code = 'SYS_SALES_CHANNELS';
UPDATE dynamic_menu SET menu_order = 60 WHERE menu_code = 'SYS_BOM_MASTER';
UPDATE dynamic_menu SET menu_order = 70 WHERE menu_code = 'SYS_PRODUCT_BOM_INQUIRY';
UPDATE dynamic_menu SET menu_order = 80 WHERE menu_code = 'SYS_INGREDIENT_COMPLIANCE';
UPDATE dynamic_menu SET menu_order = 90 WHERE menu_code = 'SYS_BOM_CATEGORIES';

-- [생산감리 관리] (QUALITY_ROOT): 생산감리 대시보드 -> 신제품 생산감리 -> 필수 품질서류 관리
UPDATE dynamic_menu SET menu_order = 10 WHERE menu_code = 'SYS_PRODUCTION_AUDIT_DASHBOARD';
UPDATE dynamic_menu SET menu_order = 20 WHERE menu_code = 'SYS_QUALITY_PHOTO_AUDIT';
UPDATE dynamic_menu SET menu_order = 30 WHERE menu_code = 'SYS_DOCUMENT_REQUESTS';

-- [Audit 관리] (AUDIT_ROOT): 제조사 Audit 대시보드 -> 제조사 Audit 관리 -> 제조사 점검항목 관리
UPDATE dynamic_menu SET menu_order = 10 WHERE menu_code = 'SYS_MANUFACTURER_AUDIT_DASHBOARD';
UPDATE dynamic_menu SET menu_order = 20 WHERE menu_code = 'SYS_MANUFACTURER_AUDITS';
UPDATE dynamic_menu SET menu_order = 30 WHERE menu_code = 'SYS_MANUFACTURER_AUDIT_ITEMS';

-- [입고검사 관리] (INBOUND_ROOT): 입고 품질 검사 대시보드 -> 입고 품질 관리 -> 성적서 요청 이력 -> 시장출하 적부판정 기록
UPDATE dynamic_menu SET menu_order = 10 WHERE menu_code = 'SYS_QUALITY_DASHBOARD';
UPDATE dynamic_menu SET menu_order = 20 WHERE menu_code = 'SYS_QUALITY';
UPDATE dynamic_menu SET menu_order = 30 WHERE menu_code = 'SYS_COA_HISTORY';
UPDATE dynamic_menu SET menu_order = 40 WHERE menu_code = 'SYS_RELEASE_RECORD';

-- [CX 클레임 관리] (CLAIM_ROOT): 클레임 대시보드 -> LOT PPM 분석 & 근본원인 -> 클레임 조회 및 입력
UPDATE dynamic_menu SET menu_order = 10 WHERE menu_code = 'SYS_CLAIM_DASHBOARD';
UPDATE dynamic_menu SET menu_order = 20 WHERE menu_code = 'SYS_LOT_PPM_DASHBOARD';
UPDATE dynamic_menu SET menu_order = 30 WHERE menu_code = 'SYS_CLAIMS';
