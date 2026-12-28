-- 처음 설치할 때 함께 들어간 예시 품질 기록을 지운다. 업무 양식·기준정보는 남긴다.
-- 번호·제목·작성자가 시드 값이고, 수정 흔적이 없고, 하위 자료가 시드 그대로이며, 서명·결재·다른 기록의 참조가 없는 것만 대상이다.
CREATE TABLE v206_targets (tbl VARCHAR(40) NOT NULL, id BIGINT NOT NULL);

INSERT INTO v206_targets SELECT 'training_records', p.id FROM training_records p
WHERE ((p.record_no = 'TRR-202610-001' AND p.username = 'admin')
     OR (p.record_no = 'TRR-202610-002' AND p.username = 'admin'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT';

INSERT INTO v206_targets SELECT 'user_qualifications', p.id FROM user_qualifications p
WHERE ((p.certificate_number = 'CERT-MFDS-2026-001' AND p.required_course_code = 'TRC-GMP-001')
     OR (p.certificate_number = 'CERT-AUDIT-13485-09' AND p.required_course_code = 'TRC-MD-001'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT';

INSERT INTO v206_targets SELECT 'risk_assessments', p.id FROM risk_assessments p
WHERE ((p.assessment_no = 'RSK-202610-001' AND p.title = '스마트 인슐린 펜 주입기 설계 및 사용 위험성 평가')
     OR (p.assessment_no = 'RSK-202610-002' AND p.title = '히알루론산 무균 필러 제조공정 FMEA 위험 분석'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM risk_hazard_items c WHERE c.assessment_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND (SELECT COUNT(*) FROM risk_hazard_items c WHERE c.assessment_id = p.id) = CASE p.assessment_no WHEN 'RSK-202610-001' THEN 4 WHEN 'RSK-202610-002' THEN 2 ELSE 0 END;

INSERT INTO v206_targets SELECT 'design_projects', p.id FROM design_projects p
WHERE ((p.project_code = 'DP-2026-001' AND p.project_name = '차세대 스마트 인슐린 펜 인젝터 설계개발')
     OR (p.project_code = 'DP-2026-002' AND p.project_name = '고점도 무균 HA 진피 필러 프리필드 시린지 시스템'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM design_control_items c WHERE c.project_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND (SELECT COUNT(*) FROM design_control_items c WHERE c.project_id = p.id) = CASE p.project_code WHEN 'DP-2026-001' THEN 6 ELSE 0 END
  AND NOT EXISTS (SELECT 1 FROM design_review_records c WHERE c.project_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND (SELECT COUNT(*) FROM design_review_records c WHERE c.project_id = p.id) = CASE p.project_code WHEN 'DP-2026-001' THEN 2 ELSE 0 END;

INSERT INTO v206_targets SELECT 'change_requests', p.id FROM change_requests p
WHERE ((p.change_number = 'CR-202610-001' AND p.title = '스마트 인슐린 펜 리튬이온 배터리 공급사 및 보호회로 사양 변경')
     OR (p.change_number = 'CR-202610-002' AND p.title = 'HA 무균 필러 제조 조제탱크 세척 밸리데이션(CIP) 절차 개선'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM change_action_items c WHERE c.change_request_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND (SELECT COUNT(*) FROM change_action_items c WHERE c.change_request_id = p.id) = CASE p.change_number WHEN 'CR-202610-001' THEN 3 ELSE 0 END
  AND NOT EXISTS (SELECT 1 FROM electronic_signatures s WHERE (s.document_type = 'CHANGE_CONTROL' AND s.target_id = p.id) OR s.target_number = p.change_number);

INSERT INTO v206_targets SELECT 'supplier_qualifications', p.id FROM supplier_qualifications p
WHERE ((p.supplier_code = 'SUP-202610-001' AND p.business_registration_number = '120-81-12345')
     OR (p.supplier_code = 'SUP-202610-002' AND p.business_registration_number = '214-85-67890'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM supplier_evaluations c WHERE c.qualification_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND (SELECT COUNT(*) FROM supplier_evaluations c WHERE c.qualification_id = p.id) = 1
  AND NOT EXISTS (SELECT 1 FROM quality_agreements c WHERE c.qualification_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND (SELECT COUNT(*) FROM quality_agreements c WHERE c.qualification_id = p.id) = 1;

INSERT INTO v206_targets SELECT 'ncr_reports', p.id FROM ncr_reports p
WHERE ((p.ncr_number = 'NCR-202610-001' AND p.title = '원료 [포타슘하이드록사이드] 비중 기준치 이탈 부적합')
     OR (p.ncr_number = 'NCR-202610-002' AND p.title = '완제품 [인텐시브 앰플 30ml] 드롭퍼 캡 체결 토크 미달 부적합')
     OR (p.ncr_number = 'NCR-202610-003' AND p.title = '부자재 [30ml 갈색 바이알] 외장 단상자 인쇄 색상 편차')
     OR (p.ncr_number = 'NCR-202610-004' AND p.title = '반제품 벌크 [하이드라 세럼] 충진 전 이물(실리콘 파편) 혼입 부적합'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM ncr_action_items c WHERE c.ncr_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND (SELECT COUNT(*) FROM ncr_action_items c WHERE c.ncr_id = p.id) = CASE p.ncr_number WHEN 'NCR-202610-001' THEN 2 WHEN 'NCR-202610-002' THEN 2 WHEN 'NCR-202610-004' THEN 1 ELSE 0 END
  AND NOT EXISTS (SELECT 1 FROM electronic_signatures s WHERE (s.document_type = 'NCR' AND s.target_id = p.id) OR s.target_number = p.ncr_number);

INSERT INTO v206_targets SELECT 'complaint_safety_evaluations', p.id FROM complaint_safety_evaluations p
WHERE ((p.evaluation_number = 'SAFE-202610-001' AND p.title = '인텐시브 수분 크림 사용 후 안면부 급성 접촉피부염 및 부종')
     OR (p.evaluation_number = 'SAFE-202610-002' AND p.title = '립 모이스처라이저 사용 후 구순염 및 각질 탈락 (용기 분실 LOT 미상)')
     OR (p.evaluation_number = 'SAFE-202610-003' AND p.title = '멸균 일회용 필터 주사기 투약 중 플런저 실링부 약액 누출')
     OR (p.evaluation_number = 'SAFE-202610-004' AND p.title = '수술용 일회용 스킨 스테이플러 방아쇠 압력 과다 불만'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'safety_admin' AND COALESCE(p.updated_by, 'safety_admin') = 'safety_admin'
  AND NOT EXISTS (SELECT 1 FROM complaint_action_items c WHERE c.evaluation_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'safety_admin' AND COALESCE(c.updated_by, 'safety_admin') = 'safety_admin'))
  AND (SELECT COUNT(*) FROM complaint_action_items c WHERE c.evaluation_id = p.id) = CASE p.evaluation_number WHEN 'SAFE-202610-001' THEN 2 WHEN 'SAFE-202610-002' THEN 1 WHEN 'SAFE-202610-003' THEN 1 WHEN 'SAFE-202610-004' THEN 1 ELSE 0 END;

INSERT INTO v206_targets SELECT 'capa_records', p.id FROM capa_records p
WHERE ((p.capa_number = 'CAPA-202610-001' AND p.title = '시카 크림 피부 국소 발진 이상사례 관련 보존제 함량 편차 근본원인 시정조치')
     OR (p.capa_number = 'CAPA-202610-002' AND p.title = '하이드라 앰플 알루미늄 오버캡 압착 불량 및 누액 다발 NCR 시정예방조치')
     OR (p.capa_number = 'CAPA-202610-003' AND p.title = '원료 협력사 코스맥스 미생물 한도시험 시험일지 작성 지연 및 적합성 예방조치')
     OR (p.capa_number = 'CAPA-202609-001' AND p.title = '선스크린 SPF 차단지수 시험방법 국제 표준(ISO 24444) 개정에 따른 시험 밸리데이션'))
  AND p.updated_at = p.created_at AND p.created_by = 'admin' AND COALESCE(p.updated_by, 'admin') = 'admin'
  AND NOT EXISTS (SELECT 1 FROM capa_action_items c WHERE c.capa_id = p.id AND NOT (c.updated_at = c.created_at AND c.created_by = 'admin' AND COALESCE(c.updated_by, 'admin') = 'admin'))
  AND (SELECT COUNT(*) FROM capa_action_items c WHERE c.capa_id = p.id) = CASE p.capa_number WHEN 'CAPA-202610-001' THEN 3 WHEN 'CAPA-202610-002' THEN 2 WHEN 'CAPA-202609-001' THEN 1 ELSE 0 END
  AND NOT EXISTS (SELECT 1 FROM electronic_signatures s WHERE (s.document_type = 'CAPA' AND s.target_id = p.id) OR s.target_number = p.capa_number);

INSERT INTO v206_targets SELECT 'vigilance_reports', p.id FROM vigilance_reports p
WHERE ((p.report_number = 'VIG-202610-001' AND p.title = '[식약처 15일] 센텔라 보습 크림 피부 알레르기 유해사례 신속보고')
     OR (p.report_number = 'VIG-202610-002' AND p.title = '[FDA 30-Day MDR] 레이저 수술기 팁 과열 기능이상 보고'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'admin' AND COALESCE(p.updated_by, 'admin') = 'admin';

INSERT INTO v206_targets SELECT 'product_recalls', p.id FROM product_recalls p
WHERE ((p.recall_number = 'RCL-202610-001' AND p.title = '센텔라 수분 크림 특정 LOT 2등급 자진 회수'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'admin' AND COALESCE(p.updated_by, 'admin') = 'admin';

INSERT INTO v206_targets SELECT 'equipments', p.id FROM equipments p
WHERE ((p.equipment_code = 'EQ-202610-001' AND p.equipment_name = '고성능 액체크로마토그래피 (HPLC)')
     OR (p.equipment_code = 'EQ-202610-002' AND p.equipment_name = '진공유화기 500L (제조1호기)')
     OR (p.equipment_code = 'EQ-202610-003' AND p.equipment_name = '공조시스템 AHU-01 (조제/충전구역)'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'admin' AND COALESCE(p.last_modified_by, 'admin') = 'admin'
  AND NOT EXISTS (SELECT 1 FROM calibration_records c WHERE c.equipment_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'admin' AND COALESCE(c.last_modified_by, 'admin') = 'admin'))
  AND (SELECT COUNT(*) FROM calibration_records c WHERE c.equipment_id = p.id) = CASE p.equipment_code WHEN 'EQ-202610-001' THEN 1 WHEN 'EQ-202610-003' THEN 1 ELSE 0 END
  AND NOT EXISTS (SELECT 1 FROM maintenance_records c WHERE c.equipment_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'admin' AND COALESCE(c.last_modified_by, 'admin') = 'admin'))
  AND (SELECT COUNT(*) FROM maintenance_records c WHERE c.equipment_id = p.id) = CASE p.equipment_code WHEN 'EQ-202610-002' THEN 1 WHEN 'EQ-202610-003' THEN 1 ELSE 0 END;

INSERT INTO v206_targets SELECT 'environmental_monitorings', p.id FROM environmental_monitorings p
WHERE ((p.monitoring_number = 'ENV-202610-001' AND p.area = 'CLEANROOM_GRADE_C')
     OR (p.monitoring_number = 'ENV-202610-002' AND p.area = 'CLEANROOM_GRADE_D')
     OR (p.monitoring_number = 'ENV-202610-003' AND p.area = 'WEIGHING_ROOM'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'admin' AND COALESCE(p.last_modified_by, 'admin') = 'admin';

INSERT INTO v206_targets SELECT 'internal_audits', p.id FROM internal_audits p
WHERE ((p.audit_number = 'IA-20261020-001' AND p.title = '2026년 하반기 생산/품질관리 정기 내부심사')
     OR (p.audit_number = 'IA-20261110-001' AND p.title = '2026년 4분기 의료기기 설계개발 & DHF 수시 내부심사'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'admin' AND COALESCE(p.last_modified_by, 'admin') = 'admin'
  AND NOT EXISTS (SELECT 1 FROM audit_checklists c WHERE c.internal_audit_id = p.id AND NOT (c.updated_at = c.created_at AND c.created_by = 'admin' AND COALESCE(c.last_modified_by, 'admin') = 'admin'))
  AND (SELECT COUNT(*) FROM audit_checklists c WHERE c.internal_audit_id = p.id) = CASE p.audit_number WHEN 'IA-20261020-001' THEN 4 ELSE 0 END
  AND NOT EXISTS (SELECT 1 FROM audit_findings c WHERE c.internal_audit_id = p.id AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'admin' AND COALESCE(c.last_modified_by, 'admin') = 'admin'))
  AND (SELECT COUNT(*) FROM audit_findings c WHERE c.internal_audit_id = p.id) = CASE p.audit_number WHEN 'IA-20261020-001' THEN 2 ELSE 0 END
  AND NOT EXISTS (SELECT 1 FROM electronic_signatures s WHERE (s.document_type = 'INTERNAL_AUDIT' AND s.target_id = p.id) OR s.target_number = p.audit_number);

INSERT INTO v206_targets SELECT 'management_reviews', p.id FROM management_reviews p
WHERE ((p.review_number = 'MR-20261015-001' AND p.title = '2026년도 하반기 정기 품질경영시스템(QMS) 경영검토 회의'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'admin' AND COALESCE(p.last_modified_by, 'admin') = 'admin';

INSERT INTO v206_targets SELECT 'traceability_batches', p.id FROM traceability_batches p
WHERE ((p.batch_number = 'RM-202610-HA01' AND p.item_name = '의료용 고순도 히알루론산 나트륨')
     OR (p.batch_number = 'RM-202610-COL02' AND p.item_name = '저분자 가수분해 콜라겐 펩타이드')
     OR (p.batch_number = 'PK-202610-V01' AND p.item_name = '30ml 갈색 유리 바이알 및 드롭퍼')
     OR (p.batch_number = 'BLK-202610-B101' AND p.item_name = '하이드라 부스팅 세럼 벌크액')
     OR (p.batch_number = 'LOT-202610-FP01' AND p.item_name = '더파운더스 인텐시브 앰플 30ml')
     OR (p.batch_number = 'LOT-202610-FP02' AND p.item_name = '더파운더스 리커버리 세럼 50ml'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM traceability_batches c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM traceability_links c WHERE (c.parent_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') OR c.child_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02')) AND NOT (((c.parent_batch_number = 'RM-202610-HA01' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'RM-202610-COL02' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'PK-202610-V01' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP02')) AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM external_integration_logs c WHERE c.target_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.log_number IN ('INT-202610-001', 'INT-202610-002', 'INT-202610-003') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM barcode_records c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.barcode_value IN ('(01)8809123456789(10)LOT-202610-FP01(17)281015(21)SN202610001', '(01)8809123456789(10)LOT-202610-FP02(17)281025(21)SN202610002', 'QR-LOT-202610-FP01-PROD-AUTH') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'));

INSERT INTO v206_targets SELECT 'traceability_links', p.id FROM traceability_links p
WHERE ((p.parent_batch_number = 'RM-202610-HA01' AND p.child_batch_number = 'BLK-202610-B101') OR (p.parent_batch_number = 'RM-202610-COL02' AND p.child_batch_number = 'BLK-202610-B101') OR (p.parent_batch_number = 'BLK-202610-B101' AND p.child_batch_number = 'LOT-202610-FP01') OR (p.parent_batch_number = 'PK-202610-V01' AND p.child_batch_number = 'LOT-202610-FP01') OR (p.parent_batch_number = 'BLK-202610-B101' AND p.child_batch_number = 'LOT-202610-FP02'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM traceability_batches c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM traceability_links c WHERE (c.parent_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') OR c.child_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02')) AND NOT (((c.parent_batch_number = 'RM-202610-HA01' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'RM-202610-COL02' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'PK-202610-V01' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP02')) AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM external_integration_logs c WHERE c.target_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.log_number IN ('INT-202610-001', 'INT-202610-002', 'INT-202610-003') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM barcode_records c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.barcode_value IN ('(01)8809123456789(10)LOT-202610-FP01(17)281015(21)SN202610001', '(01)8809123456789(10)LOT-202610-FP02(17)281025(21)SN202610002', 'QR-LOT-202610-FP01-PROD-AUTH') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'));

INSERT INTO v206_targets SELECT 'external_integration_logs', p.id FROM external_integration_logs p
WHERE ((p.log_number = 'INT-202610-001')
     OR (p.log_number = 'INT-202610-002')
     OR (p.log_number = 'INT-202610-003'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM traceability_batches c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM traceability_links c WHERE (c.parent_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') OR c.child_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02')) AND NOT (((c.parent_batch_number = 'RM-202610-HA01' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'RM-202610-COL02' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'PK-202610-V01' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP02')) AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM external_integration_logs c WHERE c.target_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.log_number IN ('INT-202610-001', 'INT-202610-002', 'INT-202610-003') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM barcode_records c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.barcode_value IN ('(01)8809123456789(10)LOT-202610-FP01(17)281015(21)SN202610001', '(01)8809123456789(10)LOT-202610-FP02(17)281025(21)SN202610002', 'QR-LOT-202610-FP01-PROD-AUTH') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'));

INSERT INTO v206_targets SELECT 'barcode_records', p.id FROM barcode_records p
WHERE ((p.barcode_value = '(01)8809123456789(10)LOT-202610-FP01(17)281015(21)SN202610001')
     OR (p.barcode_value = '(01)8809123456789(10)LOT-202610-FP02(17)281025(21)SN202610002')
     OR (p.barcode_value = 'QR-LOT-202610-FP01-PROD-AUTH'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_INIT' AND COALESCE(p.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'
  AND NOT EXISTS (SELECT 1 FROM traceability_batches c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM traceability_links c WHERE (c.parent_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') OR c.child_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02')) AND NOT (((c.parent_batch_number = 'RM-202610-HA01' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'RM-202610-COL02' AND c.child_batch_number = 'BLK-202610-B101') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'PK-202610-V01' AND c.child_batch_number = 'LOT-202610-FP01') OR (c.parent_batch_number = 'BLK-202610-B101' AND c.child_batch_number = 'LOT-202610-FP02')) AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM external_integration_logs c WHERE c.target_batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.log_number IN ('INT-202610-001', 'INT-202610-002', 'INT-202610-003') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'))
  AND NOT EXISTS (SELECT 1 FROM barcode_records c WHERE c.batch_number IN ('RM-202610-HA01', 'RM-202610-COL02', 'PK-202610-V01', 'BLK-202610-B101', 'LOT-202610-FP01', 'LOT-202610-FP02') AND NOT (c.barcode_value IN ('(01)8809123456789(10)LOT-202610-FP01(17)281015(21)SN202610001', '(01)8809123456789(10)LOT-202610-FP02(17)281025(21)SN202610002', 'QR-LOT-202610-FP01-PROD-AUTH') AND c.updated_at = c.created_at AND c.is_deleted = FALSE AND c.created_by = 'SYSTEM_INIT' AND COALESCE(c.updated_by, 'SYSTEM_INIT') = 'SYSTEM_INIT'));

DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM complaint_safety_evaluations r WHERE r.capa_number = x.capa_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'complaint_safety_evaluations'))));
DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM vigilance_reports r WHERE r.capa_number = x.capa_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'vigilance_reports'))));
DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM product_recalls r WHERE r.capa_number = x.capa_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'product_recalls'))));
DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM audit_findings r WHERE r.capa_number = x.capa_number AND NOT (r.internal_audit_id IN (SELECT id FROM v206_targets WHERE tbl = 'internal_audits'))));
DELETE FROM v206_targets WHERE tbl = 'complaint_safety_evaluations' AND id IN (SELECT x.id FROM complaint_safety_evaluations x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.evaluation_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));
DELETE FROM v206_targets WHERE tbl = 'complaint_safety_evaluations' AND id IN (SELECT x.id FROM complaint_safety_evaluations x WHERE EXISTS (SELECT 1 FROM vigilance_reports r WHERE r.source_number = x.evaluation_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'vigilance_reports'))));
DELETE FROM v206_targets WHERE tbl = 'ncr_reports' AND id IN (SELECT x.id FROM ncr_reports x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.ncr_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));
DELETE FROM v206_targets WHERE tbl = 'risk_assessments' AND id IN (SELECT x.id FROM risk_assessments x WHERE EXISTS (SELECT 1 FROM change_requests r WHERE r.risk_assessment_code = x.assessment_no AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests'))));
DELETE FROM v206_targets WHERE tbl = 'design_projects' AND id IN (SELECT x.id FROM design_projects x WHERE EXISTS (SELECT 1 FROM change_requests r WHERE r.design_project_code = x.project_code AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests'))));
DELETE FROM v206_targets WHERE tbl = 'design_projects' AND id IN (SELECT x.id FROM design_projects x WHERE EXISTS (SELECT 1 FROM change_requests r WHERE r.item_code = x.project_code AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests'))));
DELETE FROM v206_targets WHERE tbl = 'change_requests' AND id IN (SELECT x.id FROM change_requests x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.change_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));
DELETE FROM v206_targets WHERE tbl = 'internal_audits' AND id IN (SELECT x.id FROM internal_audits x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.audit_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));
DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM complaint_safety_evaluations r WHERE r.capa_number = x.capa_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'complaint_safety_evaluations'))));
DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM vigilance_reports r WHERE r.capa_number = x.capa_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'vigilance_reports'))));
DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM product_recalls r WHERE r.capa_number = x.capa_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'product_recalls'))));
DELETE FROM v206_targets WHERE tbl = 'capa_records' AND id IN (SELECT x.id FROM capa_records x WHERE EXISTS (SELECT 1 FROM audit_findings r WHERE r.capa_number = x.capa_number AND NOT (r.internal_audit_id IN (SELECT id FROM v206_targets WHERE tbl = 'internal_audits'))));
DELETE FROM v206_targets WHERE tbl = 'complaint_safety_evaluations' AND id IN (SELECT x.id FROM complaint_safety_evaluations x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.evaluation_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));
DELETE FROM v206_targets WHERE tbl = 'complaint_safety_evaluations' AND id IN (SELECT x.id FROM complaint_safety_evaluations x WHERE EXISTS (SELECT 1 FROM vigilance_reports r WHERE r.source_number = x.evaluation_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'vigilance_reports'))));
DELETE FROM v206_targets WHERE tbl = 'ncr_reports' AND id IN (SELECT x.id FROM ncr_reports x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.ncr_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));
DELETE FROM v206_targets WHERE tbl = 'risk_assessments' AND id IN (SELECT x.id FROM risk_assessments x WHERE EXISTS (SELECT 1 FROM change_requests r WHERE r.risk_assessment_code = x.assessment_no AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests'))));
DELETE FROM v206_targets WHERE tbl = 'design_projects' AND id IN (SELECT x.id FROM design_projects x WHERE EXISTS (SELECT 1 FROM change_requests r WHERE r.design_project_code = x.project_code AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests'))));
DELETE FROM v206_targets WHERE tbl = 'design_projects' AND id IN (SELECT x.id FROM design_projects x WHERE EXISTS (SELECT 1 FROM change_requests r WHERE r.item_code = x.project_code AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests'))));
DELETE FROM v206_targets WHERE tbl = 'change_requests' AND id IN (SELECT x.id FROM change_requests x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.change_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));
DELETE FROM v206_targets WHERE tbl = 'internal_audits' AND id IN (SELECT x.id FROM internal_audits x WHERE EXISTS (SELECT 1 FROM capa_records r WHERE r.source_number = x.audit_number AND NOT (r.id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records'))));

DELETE FROM risk_hazard_items WHERE assessment_id IN (SELECT id FROM v206_targets WHERE tbl = 'risk_assessments');
DELETE FROM design_control_items WHERE project_id IN (SELECT id FROM v206_targets WHERE tbl = 'design_projects');
DELETE FROM design_review_records WHERE project_id IN (SELECT id FROM v206_targets WHERE tbl = 'design_projects');
DELETE FROM change_action_items WHERE change_request_id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests');
DELETE FROM supplier_evaluations WHERE qualification_id IN (SELECT id FROM v206_targets WHERE tbl = 'supplier_qualifications');
DELETE FROM quality_agreements WHERE qualification_id IN (SELECT id FROM v206_targets WHERE tbl = 'supplier_qualifications');
DELETE FROM ncr_action_items WHERE ncr_id IN (SELECT id FROM v206_targets WHERE tbl = 'ncr_reports');
DELETE FROM complaint_action_items WHERE evaluation_id IN (SELECT id FROM v206_targets WHERE tbl = 'complaint_safety_evaluations');
DELETE FROM capa_action_items WHERE capa_id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records');
DELETE FROM calibration_records WHERE equipment_id IN (SELECT id FROM v206_targets WHERE tbl = 'equipments');
DELETE FROM maintenance_records WHERE equipment_id IN (SELECT id FROM v206_targets WHERE tbl = 'equipments');
DELETE FROM audit_findings WHERE internal_audit_id IN (SELECT id FROM v206_targets WHERE tbl = 'internal_audits');
DELETE FROM audit_checklists WHERE internal_audit_id IN (SELECT id FROM v206_targets WHERE tbl = 'internal_audits');
DELETE FROM training_records WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'training_records');
DELETE FROM user_qualifications WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'user_qualifications');
DELETE FROM risk_assessments WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'risk_assessments');
DELETE FROM design_projects WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'design_projects');
DELETE FROM change_requests WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'change_requests');
DELETE FROM supplier_qualifications WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'supplier_qualifications');
DELETE FROM ncr_reports WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'ncr_reports');
DELETE FROM complaint_safety_evaluations WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'complaint_safety_evaluations');
DELETE FROM capa_records WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'capa_records');
DELETE FROM vigilance_reports WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'vigilance_reports');
DELETE FROM product_recalls WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'product_recalls');
DELETE FROM equipments WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'equipments');
DELETE FROM environmental_monitorings WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'environmental_monitorings');
DELETE FROM internal_audits WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'internal_audits');
DELETE FROM management_reviews WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'management_reviews');
DELETE FROM traceability_links WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'traceability_links');
DELETE FROM external_integration_logs WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'external_integration_logs');
DELETE FROM barcode_records WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'barcode_records');
DELETE FROM traceability_batches WHERE id IN (SELECT id FROM v206_targets WHERE tbl = 'traceability_batches');
DROP TABLE v206_targets;

-- 관리 문서: 본문은 두고 초안으로 되돌리며 검토자·승인자·시행일을 비운다.
UPDATE controlled_documents SET status = 'DRAFT', reviewer_name = NULL, approver_name = NULL, effective_date = NULL
WHERE id IN (SELECT p.id FROM controlled_documents p WHERE ((p.doc_no = 'QM-COS-001' AND p.title = '화장품 우수제조관리기준 품질매뉴얼 (ISO 22716)' AND p.author_name = '품질책임자')
     OR (p.doc_no = 'QM-MD-001' AND p.title = '의료기기 품질경영시스템 매뉴얼 (ISO 13485:2016)' AND p.author_name = '품질책임자')
     OR (p.doc_no = 'SOP-QA-001' AND p.title = '통제문서 및 개정관리 절차서' AND p.author_name = 'QA담당자')
     OR (p.doc_no = 'SOP-QA-002' AND p.title = '시정 및 예방조치 (CAPA) 운영 절차서' AND p.author_name = 'QA담당자')
     OR (p.doc_no = 'WI-RA-001' AND p.title = '설계이력파일 (DHF) 작성 및 관리 지침서' AND p.author_name = 'R&D연구원')
     OR (p.doc_no = 'FORM-MD-001' AND p.title = '의료기기 제품표준서 (DMR) 기본 양식' AND p.author_name = '생산기술담당'))
  AND p.status = 'EFFECTIVE' AND p.approval_doc_id IS NULL AND p.updated_at = p.created_at AND p.is_deleted = FALSE AND p.created_by = 'SYSTEM_SEED' AND COALESCE(p.updated_by, 'SYSTEM_SEED') = 'SYSTEM_SEED'
  AND NOT EXISTS (SELECT 1 FROM electronic_signatures s WHERE (s.document_type = 'CONTROLLED_DOCUMENT' AND s.target_id = p.id) OR s.target_number = p.doc_no)
  AND NOT EXISTS (SELECT 1 FROM approval_documents a JOIN approval_doc_types t ON t.id = a.doc_type_id WHERE t.code = 'CONTROLLED_DOC' AND a.source_record_id = p.id));

-- Part 11 자가평가: 요구사항 문구만 남기고 미평가로 되돌린다.
UPDATE part11_assessment_items SET compliance_status = 'NOT_ASSESSED', implementation_summary = NULL, evidence_document = NULL, assessed_by = NULL, assessed_date = NULL, verified_by = NULL
WHERE id IN (SELECT p.id FROM part11_assessment_items p WHERE ((p.section_code = '§11.10(a)' AND p.requirement_title = '컴퓨터화 시스템 밸리데이션(CSV)' AND p.assessed_by = 'admin' AND p.verified_by = '대표이사 홍길동' AND p.implementation_summary = '소프트웨어 수명주기 전 단계에 걸친 IQ/OQ/PQ 프로토콜 검증 및 통합 회귀 테스트 프레임워크 운영 (39건 100% 통과)')
     OR (p.section_code = '§11.10(b)' AND p.requirement_title = '기록 사본 생성 및 가독성 보장' AND p.assessed_by = 'admin' AND p.verified_by = '품질책임자 김품질' AND p.implementation_summary = '화면 뷰어 및 CSV 내보내기 기능 전 모듈 기본 제공, 하이브리드 인쇄용 21 CFR §11.50 서명 매니페스트 블록 자동 출력')
     OR (p.section_code = '§11.10(c)' AND p.requirement_title = '시간 스탬프 감사추적(Audit Trail)' AND p.assessed_by = 'admin' AND p.verified_by = '대표이사 홍길동' AND p.implementation_summary = 'Spring Transaction 동기 커밋 기반 audit_logs 테이블 운영 (유실률 0%), SHA-256 record_hash 무결성 검증, 물리 삭제 원천 금지')
     OR (p.section_code = '§11.10(d)' AND p.requirement_title = '시스템 접근 통제(Access Control)' AND p.assessed_by = 'admin' AND p.verified_by = '품질책임자 김품질' AND p.implementation_summary = 'Spring Security RBAC 기반 역할/권한(Role/Permission) 2계층 인가, OriginRefererGuardFilter(DEC-08) 비인가 접근 차단')
     OR (p.section_code = '§11.10(e)' AND p.requirement_title = '감사추적의 독립성 및 보존' AND p.assessed_by = 'admin' AND p.verified_by = '대표이사 홍길동' AND p.implementation_summary = '감사추적 테이블에 대한 UPDATE/DELETE 쿼리 차단, DB 레벨 감사추적 10년 법정보존 파티셔닝 정책 적용')
     OR (p.section_code = '§11.50' AND p.requirement_title = '전자서명 매니페스트(Signature Manifestations)' AND p.assessed_by = 'admin' AND p.verified_by = '품질책임자 김품질' AND p.implementation_summary = '전자서명 발행 시 JSON 서명 매니페스트 생성 및 화면/인쇄 시 서명자/일시/의도(Author/Reviewer/Approver)/해시 강제 표기')
     OR (p.section_code = '§11.70' AND p.requirement_title = '전자서명 결합(Signature Linking)' AND p.assessed_by = 'admin' AND p.verified_by = '대표이사 홍길동' AND p.implementation_summary = '대상 레코드 ID 및 본문 속성과 타임스탬프를 Salt로 결합한 SHA-256 무결성 해시를 서명 원장에 동기 저장')
     OR (p.section_code = '§11.200' AND p.requirement_title = '전자서명 제어 및 2차 재인증' AND p.assessed_by = 'admin' AND p.verified_by = '품질책임자 김품질' AND p.implementation_summary = '전자서명 생성 모달에서 계정 비밀번호 재입력 강제 및 BCryptPasswordEncoder 일치 여부 실시간 가드 검증'))
  AND p.compliance_status = 'COMPLIANT' AND p.updated_at = p.created_at AND p.is_deleted = FALSE);

-- 원본 보존 정책: 정책 내용은 두고 승인자·승인일만 비운다.
UPDATE official_record_policies SET approved_by = NULL, effective_date = NULL
WHERE id IN (SELECT p.id FROM official_record_policies p WHERE ((p.policy_code = 'POL-REC-01' AND p.policy_title = '완제품 출하승인서 공식 원본 및 보존 규정' AND p.approved_by = '대표이사 홍길동' AND p.effective_date = '2026-01-01')
     OR (p.policy_code = 'POL-REC-02' AND p.policy_title = '시정 및 예방조치(CAPA) 보고서 공식 원본 규정' AND p.approved_by = '품질책임자 김품질' AND p.effective_date = '2026-01-01')
     OR (p.policy_code = 'POL-REC-03' AND p.policy_title = '내부심사 및 경영검토 회의록 보존 규정' AND p.approved_by = '대표이사 홍길동' AND p.effective_date = '2026-01-01')
     OR (p.policy_code = 'POL-REC-04' AND p.policy_title = '부적합품(NCR) 및 특채/폐기 보고서 규정' AND p.approved_by = '품질책임자 김품질' AND p.effective_date = '2026-01-01')
     OR (p.policy_code = 'POL-REC-05' AND p.policy_title = '설비 적격성평가(IQ/OQ/PQ) 및 교정 성적서 규정' AND p.approved_by = '생산이사 박생산' AND p.effective_date = '2026-01-01')
     OR (p.policy_code = 'POL-REC-06' AND p.policy_title = '고객 불만 및 규제기관 이상사례 보고서 규정' AND p.approved_by = '품질책임자 김품질' AND p.effective_date = '2026-01-01'))
  AND p.updated_at = p.created_at AND p.is_deleted = FALSE);
