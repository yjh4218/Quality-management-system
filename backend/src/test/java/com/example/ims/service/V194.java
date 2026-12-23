package com.example.ims.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.charset.StandardCharsets;

/** V194 SQL 파일을 메모리 H2(PostgreSQL 모드)의 역할 한 행에 실행한다. */
final class V194 {

    static String apply(String roleKey, String permissions) throws Exception {
        String sql = new ClassPathResource("db/migration/V194__grant_responsible_sales_audit_disclose.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        SingleConnectionDataSource db = new SingleConnectionDataSource("jdbc:h2:mem:;MODE=PostgreSQL", true);
        try {
            JdbcTemplate jdbc = new JdbcTemplate(db);
            jdbc.execute("CREATE TABLE roles (role_key VARCHAR(50), allowed_permissions TEXT)");
            jdbc.update("INSERT INTO roles VALUES (?, ?)", roleKey, permissions);
            jdbc.execute(sql);
            return jdbc.queryForObject("SELECT allowed_permissions FROM roles", String.class);
        } finally {
            db.destroy();
        }
    }
}
