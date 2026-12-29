package com.example.ims;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** V206 예시 품질 기록 삭제·초기화를 H2 PostgreSQL 모드에서 검증한다. PostgreSQL 검증을 대신하지 않는다. */
class SampleRecordRemovalMigrationTest {

    private static final List<String> SAMPLE_TABLES = List.of(
            "training_records", "user_qualifications", "risk_assessments", "risk_hazard_items",
            "design_projects", "design_control_items", "design_review_records", "change_requests", "change_action_items",
            "supplier_qualifications", "supplier_evaluations", "quality_agreements",
            "traceability_batches", "traceability_links", "external_integration_logs", "barcode_records",
            "ncr_reports", "ncr_action_items", "complaint_safety_evaluations", "complaint_action_items",
            "capa_records", "capa_action_items", "vigilance_reports", "product_recalls",
            "equipments", "calibration_records", "maintenance_records", "environmental_monitorings",
            "internal_audits", "audit_checklists", "audit_findings", "management_reviews");

    private final DriverManagerDataSource dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:sample-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;MODE=PostgreSQL", "sa", "");
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .baselineOnMigrate(true).target(target).load().migrate();
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private int rows(String table) {
        return count("SELECT COUNT(*) FROM " + table);
    }

    @Test
    @DisplayName("빈 DB: 예시 기록은 남지 않고 양식과 기준정보는 미실시 상태로 남는다")
    void freshDatabaseHasNoSampleRecords() {
        migrate("latest");

        assertThat(SAMPLE_TABLES).allSatisfy(table -> assertThat(rows(table)).as(table).isZero());
        assertThat(rows("training_courses")).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM controlled_documents WHERE status = 'DRAFT' AND reviewer_name IS NULL "
                + "AND approver_name IS NULL AND effective_date IS NULL AND content IS NOT NULL")).isEqualTo(6);
        assertThat(count("SELECT COUNT(*) FROM part11_assessment_items WHERE compliance_status = 'NOT_ASSESSED' "
                + "AND implementation_summary IS NULL AND evidence_document IS NULL AND assessed_by IS NULL "
                + "AND assessed_date IS NULL AND verified_by IS NULL AND requirement_details IS NOT NULL")).isEqualTo(8);
        assertThat(count("SELECT COUNT(*) FROM official_record_policies WHERE approved_by IS NULL "
                + "AND effective_date IS NULL AND is_active = TRUE AND retention_period_years > 0")).isEqualTo(6);
    }

    @Test
    @DisplayName("사용자가 고쳤거나 자료를 붙였거나 가리키는 기록은 통째로 남는다")
    void userTouchedRecordsArePreserved() {
        migrate("205");
        String later = "updated_at = DATEADD('MINUTE', 1, updated_at)";
        // 본문 수정
        jdbc.update("UPDATE capa_records SET problem_description = '실제 내용', " + later + " WHERE capa_number = 'CAPA-202610-002'");
        // 하위 자료 추가
        jdbc.update("INSERT INTO risk_hazard_items (assessment_id, item_no, category, hazard, hazardous_situation, harm, "
                + "initial_severity, initial_probability, initial_risk_score, initial_acceptability, control_category, "
                + "control_measures, control_status, residual_severity, residual_probability, residual_risk_score, "
                + "residual_acceptability, created_by, updated_by) "
                + "SELECT assessment_id, 'HAZ-900', category, hazard, hazardous_situation, harm, initial_severity, "
                + "initial_probability, initial_risk_score, initial_acceptability, control_category, control_measures, "
                + "control_status, residual_severity, residual_probability, residual_risk_score, residual_acceptability, "
                + "'user1', 'user1' FROM risk_hazard_items WHERE item_no = 'HAZ-003'");
        // 하위 자료 수정
        jdbc.update("UPDATE ncr_action_items SET " + later + " WHERE ncr_id = "
                + "(SELECT id FROM ncr_reports WHERE ncr_number = 'NCR-202610-002')");
        // 이어진 추적 자료 중 하나 수정
        jdbc.update("UPDATE barcode_records SET " + later + " WHERE serial_number = 'SN202610002'");
        // 문서·자가평가·정책 수정
        jdbc.update("UPDATE controlled_documents SET content = '우리 회사 절차', " + later + " WHERE doc_no = 'SOP-QA-001'");
        jdbc.update("UPDATE part11_assessment_items SET " + later + " WHERE section_code = '§11.50'");
        jdbc.update("UPDATE official_record_policies SET " + later + " WHERE policy_code = 'POL-REC-02'");
        int riskRows = rows("risk_hazard_items");
        int batchRows = rows("traceability_batches");

        migrate("latest");

        assertThat(jdbc.queryForList("SELECT capa_number FROM capa_records", String.class))
                .containsExactly("CAPA-202610-002");
        assertThat(rows("capa_action_items")).isEqualTo(2);
        // CAPA-202610-002 가 가리키는 부적합과, 하위 자료를 고친 부적합이 남는다
        assertThat(jdbc.queryForList("SELECT ncr_number FROM ncr_reports ORDER BY ncr_number", String.class))
                .contains("NCR-202610-001", "NCR-202610-002").doesNotContain("NCR-202610-003", "NCR-202610-004");
        assertThat(jdbc.queryForList("SELECT assessment_no FROM risk_assessments", String.class))
                .containsExactly("RSK-202610-001");
        assertThat(rows("risk_hazard_items")).isEqualTo(riskRows - 2);
        assertThat(rows("traceability_batches")).isEqualTo(batchRows);
        assertThat(rows("traceability_links")).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM controlled_documents WHERE doc_no = 'SOP-QA-001' "
                + "AND status = 'EFFECTIVE' AND approver_name IS NOT NULL")).isOne();
        assertThat(count("SELECT COUNT(*) FROM part11_assessment_items WHERE compliance_status = 'COMPLIANT'")).isOne();
        assertThat(count("SELECT COUNT(*) FROM official_record_policies WHERE approved_by IS NOT NULL")).isOne();
    }

    private static final String SAMPLE_MAKERS =
            "SELECT name FROM manufacturers WHERE identification_code LIKE 'M-2026-00%' ORDER BY identification_code";

    private static final String SAMPLE_DEPARTMENTS =
            "SELECT COUNT(*) FROM departments WHERE company_name IN ('글로벌 코스메틱', '퓨어 네이처', '에코 펫푸드')";

    @Test
    @DisplayName("표준 부서를 고친 제조사는 부서와 함께 남는다")
    void manufacturerWithChangedDepartmentIsPreserved() {
        migrate("206");
        jdbc.update("UPDATE departments SET name = '해외영업팀' WHERE company_name = '퓨어 네이처' AND code = 'SALES'");

        migrate("latest");

        assertThat(jdbc.queryForList(SAMPLE_MAKERS, String.class)).containsExactly("퓨어 네이처");
        assertThat(count(SAMPLE_DEPARTMENTS)).isEqualTo(9);
    }

    @Test
    @DisplayName("빈 DB: 견본 제조사와 견본 부자재는 남지 않고, 다시 실행해도 문제없다")
    void freshDatabaseHasNoSampleManufacturersOrMaterials() {
        migrate("latest");
        migrate("latest");

        assertThat(jdbc.queryForList(SAMPLE_MAKERS, String.class)).isEmpty();
        assertThat(count("SELECT COUNT(*) FROM master_packaging_materials WHERE bom_code LIKE 'MAT-%'")).isZero();
        assertThat(count(SAMPLE_DEPARTMENTS)).isZero();
    }

    @Test
    @DisplayName("고쳤거나 다른 자료가 가리키는 제조사·부자재는 남는다")
    void touchedOrReferencedManufacturersAndMaterialsArePreserved() {
        migrate("206");
        // 제조사: 하나는 내용을 고치고, 하나는 파일이 달려 있고, 하나는 이름으로 적혀 있다
        jdbc.update("UPDATE manufacturers SET contact_person = '실담당' WHERE identification_code = 'M-2026-001'");
        jdbc.update("INSERT INTO manufacturer_files (manufacturer_id, file_name) "
                + "SELECT id, 'a.pdf' FROM manufacturers WHERE identification_code = 'M-2026-002'");
        jdbc.update("UPDATE master_packaging_materials SET manufacturer = '에코 펫푸드' WHERE bom_code = 'MAT-ETC-0001'");
        // 부자재: 하나는 층 구성이 달려 있고, 하나는 수정 시각이 있다
        jdbc.update("INSERT INTO master_packaging_material_layers (layer_seq, material_name, weight, thickness, master_material_id) "
                + "SELECT 1, 'PET', 1, 1, id FROM master_packaging_materials WHERE bom_code = 'MAT-CNT-0001'");
        jdbc.update("UPDATE master_packaging_materials SET updated_at = DATEADD('DAY', 1, CURRENT_TIMESTAMP) "
                + "WHERE bom_code = 'MAT-CAP-0001'");

        migrate("latest");

        assertThat(jdbc.queryForList(SAMPLE_MAKERS, String.class))
                .containsExactly("글로벌 코스메틱", "퓨어 네이처", "에코 펫푸드");
        assertThat(count(SAMPLE_DEPARTMENTS)).isEqualTo(27);
        assertThat(jdbc.queryForList("SELECT bom_code FROM master_packaging_materials WHERE bom_code LIKE 'MAT-%' "
                + "ORDER BY bom_code", String.class))
                .containsExactly("MAT-CAP-0001", "MAT-CNT-0001", "MAT-ETC-0001");
    }

    @Test
    @DisplayName("승인일 없이 승인자만 있는 보존 정책은 승인자를 비우고, 둘 다 있으면 둔다")
    void approverWithoutDateIsCleared() {
        migrate("207");
        jdbc.update("UPDATE official_record_policies SET approved_by = 'user1' WHERE policy_code = 'POL-REC-01'");
        jdbc.update("UPDATE official_record_policies SET approved_by = 'user2', effective_date = CURRENT_DATE "
                + "WHERE policy_code = 'POL-REC-02'");

        migrate("latest");

        assertThat(jdbc.queryForList("SELECT approved_by FROM official_record_policies WHERE approved_by IS NOT NULL",
                String.class)).containsExactly("user2");
        assertThat(count("SELECT COUNT(*) FROM official_record_policies WHERE version = 0")).isEqualTo(6);
    }
}
