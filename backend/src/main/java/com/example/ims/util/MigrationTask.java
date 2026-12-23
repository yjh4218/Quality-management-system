package com.example.ims.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * [기능 정의] `local` 프로파일 기동 시 안내 로그만 남긴다. 스키마와 기준 데이터는 Flyway 가 관리한다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Profile("local")
public class MigrationTask implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    /**
     * 애플리케이션 기동 시 스키마 마이그레이션 및 초기 데이터 시딩 작업을 순차 실행합니다.
     *
     * @param args 커맨드라인 인자
     */
    @Override
    public void run(String... args) {
        // [P2-1] 기동 시 런타임 ALTER TABLE / CREATE TABLE 및 자동 시딩은 Flyway 마이그레이션(V170)으로 이관됨.
        // 앱 기동 시에는 스키마 변경 및 자동 시딩 SQL을 실행하지 않는다.
        log.info("MigrationTask: runtime DDL and seeding are disabled (managed by Flyway migrations).");
    }

}
