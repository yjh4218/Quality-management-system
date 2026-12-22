package com.example.ims;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Flyway 를 끄는 ci 프로파일 테스트용: V180 의 역할 구문만 실행한다. */
public final class ReferenceRoleSeed {

    private ReferenceRoleSeed() {
    }

    public static void apply(JdbcTemplate jdbc) {
        try (var in = new ClassPathResource("db/migration/V180__seed_reference_data.sql").getInputStream()) {
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "")
                    .replaceAll("(?m)^--.*$", "");
            for (String statement : sql.split(";\n")) {
                String s = statement.trim();
                if (s.startsWith("INSERT INTO roles ") || s.startsWith("UPDATE roles SET allowed_menus")) {
                    jdbc.execute(s);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
