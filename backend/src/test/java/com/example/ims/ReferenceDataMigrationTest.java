package com.example.ims;

import com.example.ims.service.DocumentRequestService;
import com.example.ims.service.OfficialRecordPolicyService;
import com.example.ims.service.ProductService;
import com.example.ims.service.RegulatoryCrawlerService;
import com.example.ims.service.SystemInitializationService;
import com.example.ims.util.SystemStartupRunner;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * V180~V183 기준 데이터 이관·권한 보강(H2 PostgreSQL 모드)과 초기화 실패 시 기동 중단을 검증한다.
 * PostgreSQL 검증을 대신하지 않는다.
 */
class ReferenceDataMigrationTest {

    private static final List<String> QUALITY_MODULES =
            List.of("controlledDocuments", "trainingManagement", "riskManagement", "csvValidation");

    private final DriverManagerDataSource dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:refdata-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;MODE=PostgreSQL", "sa", "");
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .baselineOnMigrate(true).target(target).load().migrate();
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private String menus(String roleKey) {
        return jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = ?", String.class, roleKey);
    }

    @Test
    @DisplayName("빈 DB: 마이그레이션만으로 기준 데이터가 구성된다")
    void emptyDatabaseHasReferenceData() {
        migrate("latest");

        assertThat(count("SELECT COUNT(*) FROM roles")).isEqualTo(7);
        assertThat(count("SELECT COUNT(*) FROM roles WHERE allowed_menus IS NULL OR allowed_permissions IS NULL")).isZero();
        assertThat(count("SELECT COUNT(*) FROM departments WHERE company_name = '더파운더즈'")).isEqualTo(16);
        // 견본 제조사와 그 표준 부서는 V207에서 지워진다
        assertThat(count("SELECT COUNT(*) FROM departments")).isEqualTo(16);
        assertThat(count("SELECT COUNT(*) FROM approval_doc_types")).isEqualTo(7);
        assertThat(count("SELECT COUNT(*) FROM dashboard_layouts")).isEqualTo(4);
        assertThat(count("SELECT COUNT(*) FROM channel_note_categories")).isEqualTo(10);
        assertThat(count("SELECT COUNT(*) FROM channel_special_notes")).isEqualTo(34);
        assertThat(count("SELECT COUNT(*) FROM manufacturer_categories")).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM mail_categories")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM mail_templates")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT body FROM mail_templates WHERE template_code = 'CLAIM_DEFAULT'", String.class))
                .contains("${claimLink}");
        assertThat(count("SELECT COUNT(*) FROM csv_validation_projects")).isZero();
        assertThat(count("SELECT COUNT(*) FROM csv_go_live_approvals")).isZero();
        assertThat(menus("ROLE_QUALITY")).contains("\"quality\"", "\"claims\"", "\"approvalPending\"");
        QUALITY_MODULES.forEach(k -> assertThat(menus("ROLE_QUALITY")).contains("\"" + k + "\""));
        assertThat(menus("ROLE_RESPONSIBLE_SALES")).contains("\"users\"", "\"approvalPending\"");
    }

    @Test
    @DisplayName("V164 DB 업그레이드: 관리자가 바꾼 값은 유지되고 중복이 생기지 않는다")
    void upgradeFromV164KeepsAdminChanges() {
        migrate("164");
        jdbc.update("UPDATE roles SET allowed_menus = '{\"dashboard\":[\"VIEW\"],\"riskManagement\":[\"VIEW\"]}' WHERE role_key = 'ROLE_QUALITY'");
        jdbc.update("INSERT INTO dashboard_layouts (name, widget_config) VALUES ('품질팀 기본', 'EDITED')");
        jdbc.update("UPDATE sales_channels SET special_notes = 'EDITED' WHERE channel_code = 'OY'");
        jdbc.update("INSERT INTO manufacturer_categories (name, is_active) SELECT '화장품', FALSE "
                + "WHERE NOT EXISTS (SELECT 1 FROM manufacturer_categories WHERE name = '화장품')");
        jdbc.update("UPDATE manufacturer_categories SET is_active = FALSE WHERE name = '화장품'");

        // 부서의 회사명 길이(100)를 넘는 제조사명이 있어도 업그레이드가 실패하지 않아야 한다
        jdbc.update("UPDATE manufacturers SET name = ? WHERE id = (SELECT MIN(id) FROM manufacturers)", "가".repeat(120));

        migrate("latest");

        String quality = menus("ROLE_QUALITY");
        assertThat(quality).contains("\"riskManagement\":[\"VIEW\"]");
        QUALITY_MODULES.forEach(k -> assertThat(quality).containsOnlyOnce("\"" + k + "\""));
        assertThat(quality).doesNotContain("\"claims\":[\"VIEW\"");
        assertThat(jdbc.queryForObject("SELECT widget_config FROM dashboard_layouts WHERE name = '품질팀 기본'", String.class))
                .isEqualTo("EDITED");
        assertThat(jdbc.queryForObject("SELECT special_notes FROM sales_channels WHERE channel_code = 'OY'", String.class))
                .isEqualTo("EDITED");
        assertThat(count("SELECT COUNT(*) FROM manufacturer_categories WHERE name = '화장품' AND is_active = FALSE")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM (SELECT company_name, code FROM departments GROUP BY company_name, code HAVING COUNT(*) > 1) d")).isZero();
        assertThat(count("SELECT COUNT(*) FROM (SELECT channel_id, category_id FROM channel_special_notes GROUP BY channel_id, category_id HAVING COUNT(*) > 1) n")).isZero();
    }

    @Test
    @DisplayName("2-8: 화면에서 끈 이력이 있는 모듈 권한은 다시 켜지 않는다")
    void removedPermissionIsNotGrantedAgain() {
        migrate("180");
        Long roleId = jdbc.queryForObject("SELECT id FROM roles WHERE role_key = 'ROLE_QUALITY'", Long.class);
        jdbc.update("INSERT INTO audit_logs (entity_type, entity_id, action, modifier, modified_at, change_detail) "
                        + "VALUES ('ROLE_PERMISSIONS_UPDATE', 0, 'ROLE_PERMISSIONS_UPDATE', 'admin', CURRENT_TIMESTAMP, ?)",
                "역할 [품질 담당자](ID:" + roleId + ") 권한 변경 완료 | [메뉴] 이전:({\"riskManagement\":[\"VIEW\"]}) -> 신규:({})");

        migrate("latest");

        assertThat(menus("ROLE_QUALITY")).doesNotContain("riskManagement")
                .contains("trainingManagement", "csvValidation", "controlledDocuments")
                .doesNotContain("\"claims\":[\"VIEW\"");
    }

    @Test
    @DisplayName("2-8: 메뉴를 바꾼 기존 DB 의 품질 역할에도 없는 NCR·CAPA 권한만 추가한다")
    void ncrAndCapaAreAppendedOnlyWhenMissing() {
        migrate("164");
        jdbc.update("UPDATE roles SET allowed_menus = '{\"dashboard\":[\"VIEW\"],\"ncrManagement\":[\"VIEW\"]}' WHERE role_key = 'ROLE_QUALITY'");

        migrate("latest");

        assertThat(menus("ROLE_QUALITY"))
                .containsOnlyOnce("\"ncrManagement\"")
                .contains("\"ncrManagement\":[\"APPROVE\",\"VIEW\"]",
                        // 삭제 칸은 해당 API 가 없어 V200 이 뺀다
                        "\"capaManagement\":[\"APPROVE\",\"VIEW\",\"EDIT\"]");
    }

    @Test
    @DisplayName("2-8: 화면에서 끈 NCR 권한은 다시 켜지 않는다")
    void removedNcrPermissionIsNotGrantedAgain() {
        migrate("180");
        Long roleId = jdbc.queryForObject("SELECT id FROM roles WHERE role_key = 'ROLE_QUALITY'", Long.class);
        jdbc.update("UPDATE roles SET allowed_menus = '{\"dashboard\":[\"VIEW\"]}' WHERE id = ?", roleId);
        jdbc.update("INSERT INTO audit_logs (entity_type, entity_id, action, modifier, modified_at, change_detail) "
                        + "VALUES ('ROLE_PERMISSIONS_UPDATE', 0, 'ROLE_PERMISSIONS_UPDATE', 'admin', CURRENT_TIMESTAMP, ?)",
                "역할 [품질 담당자](ID:" + roleId + ") 권한 변경 완료 | [메뉴] 이전:({\"ncrManagement\":[\"VIEW\"]}) -> 신규:({})");

        migrate("latest");

        // V197 은 조회·수정·삭제 없이 승인 칸만 넣는다
        assertThat(menus("ROLE_QUALITY")).contains("\"ncrManagement\":[\"APPROVE\"]", "capaManagement");
    }

    private SystemInitializationService initService(DocumentRequestService documents) {
        TransactionTemplate tx = new TransactionTemplate(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource));
        return new SystemInitializationService(jdbc, mock(com.example.ims.repository.UserRepository.class),
                mock(org.springframework.security.crypto.password.PasswordEncoder.class), new MockEnvironment(),
                documents, tx, mock(OfficialRecordPolicyService.class));
    }

    @Test
    @DisplayName("2-2: 초기화 작업이 실패하면 기동 러너가 예외를 던진다")
    void initializationFailureStopsStartup() {
        migrate("latest");
        DocumentRequestService documents = mock(DocumentRequestService.class);
        when(documents.syncAllMasterProductRequirements()).thenThrow(new IllegalStateException("injected"));
        when(documents.toString()).thenReturn("documents");
        SystemStartupRunner runner = new SystemStartupRunner(initService(documents),
                mock(RegulatoryCrawlerService.class), mock(ProductService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(runner, "adminInitialPassword", "");

        assertThatThrownBy(runner::run)
                .hasMessageContaining("syncMasterProductRequirements")
                .hasRootCauseMessage("injected");
    }

    @Test
    @DisplayName("2-2: DB 에 연결할 수 없으면 초기화가 예외를 던진다")
    void unreachableDatabaseStopsStartup() {
        JdbcTemplate broken = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:tcp://127.0.0.1:1/none", "sa", ""));
        SystemInitializationService service = new SystemInitializationService(broken,
                mock(com.example.ims.repository.UserRepository.class),
                mock(org.springframework.security.crypto.password.PasswordEncoder.class), new MockEnvironment(),
                mock(DocumentRequestService.class), mock(TransactionTemplate.class),
                mock(OfficialRecordPolicyService.class));

        assertThatThrownBy(() -> service.seedAndRepairData(null))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }
}
