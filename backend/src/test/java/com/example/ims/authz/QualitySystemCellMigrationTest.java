package com.example.ims.authz;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/** V200: 기본 역할의 칸이 승인표와 같고, 적힌 칸 밖은 건드리지 않는다. */
class QualitySystemCellMigrationTest extends AuthzTestBase {

    private static final List<String> MENUS = List.of("capaManagement", "ncrManagement", "complaintSafetyManagement",
            "designControls", "facilityManagement", "internalAuditManagement", "officialRecords", "riskManagement",
            "supplierManagement", "traceabilityManagement", "trainingManagement", "vigilanceRecallManagement",
            "changeControl");
    private static final Set<String> VED = Set.of("VIEW", "EDIT", "DELETE");

    @Test
    @DisplayName("기본 시드에 적용한 뒤 역할별 칸이 승인표와 같다")
    void defaultCells() throws Exception {
        seedRoles();
        assertCells("ROLE_RESPONSIBLE_SALES", Map.of(
                "capaManagement", Set.of("VIEW", "APPROVE"),
                "ncrManagement", Set.of("VIEW", "EDIT", "APPROVE"),
                "complaintSafetyManagement", Set.of("VIEW"),
                "officialRecords", Set.of("VIEW", "EDIT", "DELETE", "APPROVE", "SIGN"),
                "vigilanceRecallManagement", Set.of("VIEW", "EDIT", "APPROVE")), VED);
        assertCells("ROLE_QUALITY", Map.of(
                "capaManagement", Set.of("VIEW", "EDIT", "APPROVE"),
                "ncrManagement", Set.of("VIEW", "EDIT", "APPROVE"),
                "complaintSafetyManagement", Set.of("VIEW", "EDIT", "DELETE", "APPROVE"),
                "officialRecords", Set.of("VIEW", "EDIT", "DELETE", "APPROVE", "SIGN"),
                "vigilanceRecallManagement", Set.of("VIEW", "EDIT", "DELETE", "APPROVE")), VED);
        assertCells("ROLE_DEVICE", Map.of(
                "capaManagement", Set.of("VIEW", "EDIT"),
                "ncrManagement", Set.of("VIEW", "EDIT"),
                "complaintSafetyManagement", Set.of("VIEW", "EDIT"),
                "facilityManagement", Set.of("VIEW", "EDIT"),
                "internalAuditManagement", Set.of("VIEW", "EDIT"),
                "officialRecords", Set.of("VIEW", "EDIT", "SIGN"),
                "vigilanceRecallManagement", Set.of("VIEW", "EDIT", "DELETE", "APPROVE")), VED);
        for (String role : List.of("ROLE_SALES", "ROLE_USER", "ROLE_MANUFACTURER")) {
            assertCells(role, Map.of(), Set.of());
        }
    }

    @Test
    @DisplayName("고친 값이 있는 역할은 적힌 칸만 더하고 빼며, 다시 적용해도 같고, 다른 역할은 그대로다")
    void keepsOtherCells() {
        seedRoles();
        rolledBack(() -> {
            String custom = "{\"capaManagement\":[\"DELETE\",\"EDIT\",\"VIEW\"],\"products\":[\"VIEW\",\"EDIT\",\"DELETE\"]}";
            jdbc.update("UPDATE roles SET allowed_menus = ? WHERE role_key = 'ROLE_RESPONSIBLE_SALES'", custom);
            saveRole("ROLE_PF_V200", custom, "[]");
            roles.flush();

            apply();
            String once = menus("ROLE_RESPONSIBLE_SALES");
            apply();

            assertThat(menus("ROLE_RESPONSIBLE_SALES")).isEqualTo(once);
            Map<String, List<String>> cells = parse(once);
            assertThat(cells.get("capaManagement")).containsExactly("APPROVE", "VIEW");
            assertThat(cells.get("ncrManagement")).containsExactly("APPROVE");
            assertThat(cells.get("products")).containsExactly("VIEW", "EDIT", "DELETE");
            assertThat(menus("ROLE_PF_V200")).isEqualTo(custom);
            return null;
        });
    }

    @Test
    @DisplayName("마이그레이션으로 만든 DB 에는 적용 전 값의 사본이 있다")
    void backupTable() {
        Integer history = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE LOWER(table_name) = 'flyway_schema_history'", Integer.class);
        org.junit.jupiter.api.Assumptions.assumeTrue(history != null && history > 0, "Flyway 를 쓰는 DB 에서만 확인");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM roles_backup_v200", Integer.class)).isPositive();
    }

    private void assertCells(String role, Map<String, Set<String>> special, Set<String> others) throws Exception {
        Map<String, List<String>> cells = parse(menus(role));
        for (String menu : MENUS) {
            assertThat(new TreeSet<>(cells.getOrDefault(menu, List.of()))).as(role + " " + menu)
                    .isEqualTo(new TreeSet<>(special.getOrDefault(menu, others)));
        }
    }

    private String menus(String role) {
        return jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = ?", String.class, role);
    }

    private static Map<String, List<String>> parse(String json) {
        try {
            return new ObjectMapper().readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException(json, e);
        }
    }

    private void apply() {
        try (var in = new ClassPathResource("db/migration/V200__connect_quality_system_permissions.sql").getInputStream()) {
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "")
                    .replaceAll("(?m)^--.*$", "");
            List<String> statements = new ArrayList<>(List.of(sql.split(";\n")));
            statements.stream().map(String::trim).filter(s -> s.startsWith("UPDATE roles")).forEach(jdbc::execute);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
