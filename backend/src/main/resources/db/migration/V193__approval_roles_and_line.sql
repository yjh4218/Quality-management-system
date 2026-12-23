-- V193: 역할·결재선 (책임판매관리자 명칭, 전자결재 권한, 기본 결재선 파트장→팀장)

UPDATE roles SET display_name = '책임판매관리자'
WHERE role_key = 'ROLE_RESPONSIBLE_SALES' AND display_name = '화장품책임판매관리자';

-- 없는 경우에만 추가한다. 관리자가 화면에서 끈 이력이 있으면 그대로 둔다.
UPDATE roles SET allowed_menus = SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1)
        || ',"approvals":["VIEW","EDIT"]}'
WHERE role_key IN ('ROLE_QUALITY', 'ROLE_RESPONSIBLE_SALES')
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%"approvals"%'
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"approvals"%')
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.action = 'ROLE_PERMISSIONS_UPDATE'
        AND a.change_detail LIKE '%](ID:' || CAST(roles.id AS VARCHAR) || ') %'
        AND a.change_detail LIKE '%"approvals"%');

-- 시스템이 만든 기본 결재선(version 1, 화면에서 저장한 이력 없음, 부서장 1단계)만 파트장→팀장으로 바꾼다.
INSERT INTO approval_template_steps (template_id, step_order, step_type, assignee_type, assignee_role, is_required)
SELECT s.template_id, 0, 'APPROVAL', 'ROLE', 'DEPUTY_HEAD', TRUE
FROM approval_template_steps s JOIN approval_templates t ON t.id = s.template_id
WHERE t.is_current = TRUE AND t.version = 1
  AND s.step_order = 1 AND s.step_type = 'APPROVAL' AND s.assignee_type IN ('ROLE', 'SUBMITTER_MANAGER')
  AND s.assignee_role = 'DEPT_HEAD' AND s.assignee_department_id IS NULL
  AND (SELECT COUNT(*) FROM approval_template_steps x WHERE x.template_id = s.template_id) = 1
  AND NOT EXISTS (SELECT 1 FROM audit_logs a WHERE a.entity_type = 'APPROVAL_TEMPLATE' AND a.entity_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive a WHERE a.entity_type = 'APPROVAL_TEMPLATE' AND a.entity_id = t.id);

UPDATE approval_template_steps SET step_order = step_order + 1
WHERE template_id IN (SELECT y.template_id FROM approval_template_steps y WHERE y.step_order = 0 AND y.assignee_role = 'DEPUTY_HEAD')
  AND step_type <> 'REFERENCE';
