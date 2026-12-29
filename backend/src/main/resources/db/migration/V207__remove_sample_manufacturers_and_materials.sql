-- 처음 설치할 때 함께 들어간 견본 부자재와 견본 제조사를 지운다.
-- 시드 값이 모두 그대로이고, 수정 흔적이 없고, 어디에서도 가리키지 않는 행만 지운다.

DELETE FROM master_packaging_materials WHERE id IN (
SELECT p.id FROM master_packaging_materials p
WHERE ((p.bom_code = 'MAT-CNT-0001' AND p.component_name = '250mL 투명 PET 원형 보틀' AND p.type = '용기' AND p.detailed_type = 'PET병' AND p.detailed_material = 'PET (단일수지)' AND p.material = 'PET' AND p.weight = 28.5 AND p.thickness = 350.0 AND p.specification = 'Ø55 × 145mm (24/410)' AND p.manufacturer = '(주)삼화패키징' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-CAP-0001' AND p.component_name = '24파이 플립 원터치캡 (화이트)' AND p.type = '캡·펌프' AND p.detailed_type = '원터치캡' AND p.detailed_material = 'PP (단일수지)' AND p.material = 'PP' AND p.weight = 4.2 AND p.thickness = 200.0 AND p.specification = '24/410 Ø27 × 22mm' AND p.manufacturer = '(주)우성플라테크' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-BOX-0001' AND p.component_name = '250mL 원형용기 단상자 CCP 350g' AND p.type = '단상자·라벨' AND p.detailed_type = '단상자(CCP)' AND p.detailed_material = 'CCP 350g/m²' AND p.material = 'CCP' AND p.weight = 18.0 AND p.thickness = 400.0 AND p.specification = '58 × 58 × 150mm' AND p.manufacturer = '(주)신우지앤피' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-BOX-0002' AND p.component_name = '250mL 보틀 전면 방수 유포지 라벨' AND p.type = '단상자·라벨' AND p.detailed_type = '수축/점착 라벨' AND p.detailed_material = 'PP 유포지 (방수코팅)' AND p.material = 'PP 유포지' AND p.weight = 1.2 AND p.thickness = 50.0 AND p.specification = '120 × 90mm' AND p.manufacturer = '태양라벨인쇄' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-SHP-0001' AND p.component_name = '250mL 10구 골판지 인박스' AND p.type = '인박스·아웃박스' AND p.detailed_type = '인박스(골판지)' AND p.detailed_material = 'E골(골판지)' AND p.material = '골판지' AND p.weight = 85.0 AND p.thickness = 1500.0 AND p.specification = '295 × 120 × 155mm' AND p.manufacturer = '(주)대양제지' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-SHP-0002' AND p.component_name = '250mL 40개입 표준 골판지 아웃박스' AND p.type = '인박스·아웃박스' AND p.detailed_type = '아웃박스(골판지)' AND p.detailed_material = 'A골(골판지 DW)' AND p.material = '골판지' AND p.weight = 420.0 AND p.thickness = 4500.0 AND p.specification = '605 × 255 × 325mm' AND p.manufacturer = '(주)대양제지' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-CNT-0002' AND p.component_name = '30mL 앰플용 초자 유리병 (투명)' AND p.type = '용기' AND p.detailed_type = '초자(유리)' AND p.detailed_material = '유리(Glass)' AND p.material = '유리' AND p.weight = 62.0 AND p.thickness = 1200.0 AND p.specification = 'Ø38 × 78mm (18/415)' AND p.manufacturer = '(주)연우패키지' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-CAP-0002' AND p.component_name = '18파이 NBR 고무 스포이드 캡' AND p.type = '캡·펌프' AND p.detailed_type = '스포이드(드로퍼)' AND p.detailed_material = 'PP + NBR 고무 + 유리관 (복합재질)' AND p.material = '복합재질' AND p.weight = 8.5 AND p.thickness = 300.0 AND p.specification = '18/415 Ø22 × 82mm' AND p.manufacturer = '(주)진코스텍' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-BOX-0003' AND p.component_name = '30mL 앰플 단상자 로얄아이보리 350g' AND p.type = '단상자·라벨' AND p.detailed_type = '단상자(RIV)' AND p.detailed_material = 'RIV 350g/m²' AND p.material = 'RIV' AND p.weight = 12.5 AND p.thickness = 380.0 AND p.specification = '42 × 42 × 85mm' AND p.manufacturer = '(주)신우지앤피' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-BOX-0004' AND p.component_name = '30mL 앰플 배면 투명 라벨' AND p.type = '단상자·라벨' AND p.detailed_type = '수축/점착 라벨' AND p.detailed_material = '투명 PET지' AND p.material = 'PET' AND p.weight = 0.6 AND p.thickness = 30.0 AND p.specification = '80 × 45mm' AND p.manufacturer = '태양라벨인쇄' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-SHP-0003' AND p.component_name = '30mL 50개입 완충 일체형 아웃박스' AND p.type = '인박스·아웃박스' AND p.detailed_type = '아웃박스(골판지)' AND p.detailed_material = 'B골(골판지 SW)' AND p.material = '골판지' AND p.weight = 280.0 AND p.thickness = 3000.0 AND p.specification = '440 × 225 × 190mm' AND p.manufacturer = '(주)대양제지' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-ETC-0001' AND p.component_name = 'PE 에어캡 완충 패드' AND p.type = '부속품' AND p.detailed_type = '완충재(에어캡, 패드)' AND p.detailed_material = 'LDPE' AND p.material = 'LDPE' AND p.weight = 6.5 AND p.thickness = 80.0 AND p.specification = '300 × 300mm 2겹' AND p.manufacturer = '(주)에어플러스' AND p.is_multi_layer = false)
    OR (p.bom_code = 'MAT-ETC-0002' AND p.component_name = '실리카겔 방습제 1g' AND p.type = '부속품' AND p.detailed_type = '기타 부속품' AND p.detailed_material = '실리카겔 / 부직포' AND p.material = '실리카겔' AND p.weight = 1.0 AND p.thickness = 100.0 AND p.specification = '40 × 30mm' AND p.manufacturer = '(주)데시칸트코리아' AND p.is_multi_layer = false))
  AND (p.updated_at IS NULL OR p.updated_at = p.created_at)
  AND COALESCE(CAST(p.coating_spec AS VARCHAR(4000)), '') = '' AND COALESCE(CAST(p.printing_spec AS VARCHAR(4000)), '') = '' AND COALESCE(CAST(p.adhesive_spec AS VARCHAR(4000)), '') = '' AND COALESCE(CAST(p.post_processing_spec AS VARCHAR(4000)), '') = '' AND COALESCE(CAST(p.image_path AS VARCHAR(4000)), '') = ''
  AND NOT EXISTS (SELECT 1 FROM packaging_spec_bom_items r WHERE r.master_material_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM master_packaging_material_layers r WHERE r.master_material_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM packaging_spec_components r WHERE r.bom_code = p.bom_code)
  AND NOT EXISTS (SELECT 1 FROM wms_inbound r WHERE r.item_code = p.bom_code)
  AND NOT EXISTS (SELECT 1 FROM traceability_batches r WHERE r.item_code = p.bom_code)
  AND NOT EXISTS (SELECT 1 FROM ncr_reports r WHERE r.item_code = p.bom_code));

CREATE TABLE v207_targets (id BIGINT NOT NULL, name VARCHAR(255) NOT NULL);

INSERT INTO v207_targets
SELECT p.id, p.name FROM manufacturers p
WHERE ((p.identification_code = 'M-2026-001' AND p.manufacturer_code = 'M-2026-001' AND p.name = '글로벌 코스메틱' AND p.category = '화장품' AND p.contact_person = '이영희' AND p.phone_number = '010-1234-5678' AND p.email = 'global@example.com' AND p.active = true)
    OR (p.identification_code = 'M-2026-002' AND p.manufacturer_code = 'M-2026-002' AND p.name = '퓨어 네이처' AND p.category = '화장품' AND p.contact_person = '손흥민' AND p.phone_number = '010-9876-5432' AND p.email = 'pure@example.com' AND p.active = true)
    OR (p.identification_code = 'M-2026-003' AND p.manufacturer_code = 'M-2026-003' AND p.name = '에코 펫푸드' AND p.category = '반려동물 제품' AND p.contact_person = '차두리' AND p.phone_number = '010-5555-4444' AND p.email = 'echo@example.com' AND p.active = true))
  AND (p.updated_at IS NULL OR p.updated_at = p.created_at)
  AND p.is_deleted = FALSE
  AND COALESCE(CAST(p.department AS VARCHAR(4000)), '') = '' AND COALESCE(CAST(p.position AS VARCHAR(4000)), '') = '' AND COALESCE(CAST(p.homepage AS VARCHAR(4000)), '') = '' AND COALESCE(CAST(p.description AS VARCHAR(4000)), '') = ''
  AND NOT EXISTS (SELECT 1 FROM manufacturer_audits r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM users r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM manufacturer_invite_tokens r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM manufacturer_files r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM stored_files r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM document_requirements r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM supplier_qualifications r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM quality_agreements r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM products r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM product_shared_manufacturers r WHERE r.manufacturer_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM products r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%') OR r.manufacturer_container LIKE CONCAT('%', p.name, '%') OR r.manufacturer_label LIKE CONCAT('%', p.name, '%') OR r.manufacturer_outer_box LIKE CONCAT('%', p.name, '%') OR r.manufacturer_etc LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM claims r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM wms_inbound r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM production_audit r WHERE r.manufacturer_name LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM users r WHERE r.company_name LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM announcements r WHERE r.target_manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM notifications r WHERE r.target_company_name LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM coa_request_logs r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM mail_dispatch_histories r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM mail_recipient_approvals r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM complaint_safety_evaluations r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM medical_device_products r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM equipments r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%') OR r.supplier LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM ncr_reports r WHERE r.supplier_name LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM traceability_batches r WHERE r.supplier_or_manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM master_packaging_materials r WHERE r.manufacturer LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM packaging_spec_components r WHERE r.supplier LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM audit_logs r WHERE r.modifier_company LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM audit_logs_archive r WHERE r.modifier_company LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM claim_history r WHERE r.modifier_company LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM product_history r WHERE r.modifier_company LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM wms_inbound_history r WHERE r.modifier_company LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM production_audit_history r WHERE r.modifier_company LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM manufacturer_audit_history r WHERE r.modifier_company LIKE CONCAT('%', p.name, '%'))
  AND NOT EXISTS (SELECT 1 FROM departments r WHERE r.company_name LIKE CONCAT('%', p.name, '%') AND NOT (r.company_name = p.name AND r.is_active = TRUE
      AND ((r.code = 'SALES' AND r.name = '영업팀' AND r.display_order = 1)
        OR (r.code = 'PROD_MGMT' AND r.name = '생산관리팀' AND r.display_order = 2)
        OR (r.code = 'QC' AND r.name = '품질관리(QC)팀' AND r.display_order = 3)
        OR (r.code = 'PURCHASE' AND r.name = '구매/SCM팀' AND r.display_order = 4)
        OR (r.code = 'RND' AND r.name = '연구개발(R&D)팀' AND r.display_order = 5)
        OR (r.code = 'MGMT' AND r.name = '경영지원팀' AND r.display_order = 6)
        OR (r.code = 'ADMIN_MGMT' AND r.name = '관리팀' AND r.display_order = 7)
        OR (r.code = 'QA' AND r.name = 'QA팀' AND r.display_order = 8)
        OR (r.code = 'QUALITY' AND r.name = '품질팀' AND r.display_order = 9))
      AND NOT EXISTS (SELECT 1 FROM department_roles dr WHERE dr.department_id = r.id)
      AND NOT EXISTS (SELECT 1 FROM approval_template_steps s WHERE s.assignee_department_id = r.id)));

DELETE FROM departments WHERE company_name IN (SELECT name FROM v207_targets);
DELETE FROM manufacturers WHERE id IN (SELECT id FROM v207_targets);
DROP TABLE v207_targets;
