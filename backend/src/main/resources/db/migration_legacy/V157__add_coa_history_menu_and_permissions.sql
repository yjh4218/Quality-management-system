-- V157: 입고 검사 관리 하위 '성적서 요청 이력' 메뉴 등록 및 권한 부여 (H2 & PostgreSQL 호환)

INSERT INTO dynamic_menu (parent_id, menu_name, menu_code, menu_order, icon, is_active, menu_type)
SELECT p.id, '성적서 요청 이력', 'SYS_COA_HISTORY', 40, '📜', true, 'SYSTEM'
FROM dynamic_menu p
WHERE p.menu_code = 'INBOUND_ROOT'
  AND NOT EXISTS (SELECT 1 FROM dynamic_menu WHERE menu_code = 'SYS_COA_HISTORY');

-- 기존 SYS_QUALITY 메뉴 권한을 가진 역할에 SYS_COA_HISTORY 권한 복제
INSERT INTO dynamic_menu_permission (menu_id, role_id, can_view, can_create, can_edit, can_delete)
SELECT m_new.id, dmp.role_id, dmp.can_view, dmp.can_create, dmp.can_edit, dmp.can_delete
FROM dynamic_menu m_new
JOIN dynamic_menu m_old ON m_old.menu_code = 'SYS_QUALITY'
JOIN dynamic_menu_permission dmp ON dmp.menu_id = m_old.id
WHERE m_new.menu_code = 'SYS_COA_HISTORY'
  AND NOT EXISTS (
    SELECT 1 FROM dynamic_menu_permission existing
    WHERE existing.menu_id = m_new.id AND existing.role_id = dmp.role_id
  );

-- 관리자 및 품질/책임판매 역할에 SYS_COA_HISTORY 기본 권한 보장
INSERT INTO dynamic_menu_permission (menu_id, role_id, can_view, can_create, can_edit, can_delete)
SELECT m.id, r.id, true, true, true, false
FROM dynamic_menu m, roles r
WHERE m.menu_code = 'SYS_COA_HISTORY'
  AND r.role_key IN (
    'ROLE_ADMIN', 'ADMIN',
    'ROLE_QUALITY', 'QUALITY',
    'ROLE_QUALITY_TEAM', 'QUALITY_TEAM',
    'ROLE_QA', 'QA',
    'ROLE_QC', 'QC',
    'ROLE_RESPONSIBLE_SALES', 'RESPONSIBLE_SALES'
  )
  AND NOT EXISTS (
    SELECT 1 FROM dynamic_menu_permission existing
    WHERE existing.menu_id = m.id AND existing.role_id = r.id
  );
