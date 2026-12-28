package com.example.ims;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Flyway 를 끄는 ci 프로파일 테스트용: 역할 구문만 실행한다. */
public final class ReferenceRoleSeed {

    private ReferenceRoleSeed() {
    }

    private static final String[] ROLE_SCRIPTS = {"V180__seed_reference_data.sql",
            "V197__add_permission_action_columns.sql", "V198__connect_admin_menu_permissions.sql",
            "V199__connect_product_quality_permissions.sql", "V200__connect_quality_system_permissions.sql",
            "V201__grant_manufacturer_audit_view_edit.sql",
            "V203__grant_approval_submit_permissions.sql",
            "V204__grant_screen_cell_permissions.sql",
            "V205__grant_quality_dashboard_view.sql"};

    public static void apply(JdbcTemplate jdbc) {
        for (String script : ROLE_SCRIPTS) {
            try (var in = new ClassPathResource("db/migration/" + script).getInputStream()) {
                String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "")
                        .replaceAll("(?m)^--.*$", "");
                for (String statement : sql.split(";\n")) {
                    String s = statement.trim();
                    if (s.startsWith("INSERT INTO roles ") || s.startsWith("UPDATE roles SET allowed_")) {
                        jdbc.execute(s);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
