package com.example.ims.sync;
 
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
 
import javax.sql.DataSource;
 
/**
 * [기능 정의] 로컬 H2 기본 {@link JdbcTemplate} 및 원격 Supabase(PostgreSQL) 동기화용 {@link JdbcTemplate} 빈을 구성하는 설정 클래스.
 * [주요 역할]
 * - 기본 DataSource 기반의 `@Primary` `jdbcTemplate` 빈을 등록합니다.
 * - `supabase.datasource.*` 설정값으로 `supabaseJdbcTemplate` 빈을 생성합니다.
 * [트랜잭션/보안/성능 정책]
 * - `supabase.datasource.url`이 미설정된 환경(로컬/오프라인 등)에서는 커넥션 풀을 사용하지 않는 더미 `DriverManagerDataSource`를 반환하여 HikariCP 기동 실패를 방지합니다.
 * [연관 컴포넌트] {@link DataSyncDownService}
 */
@Configuration
public class SupabaseSyncConfig {
 
    @Value("${supabase.datasource.url:}")
    private String url;
 
    @Value("${supabase.datasource.username:}")
    private String username;
 
    @Value("${supabase.datasource.password:}")
    private String password;
 
    /**
     * Supabase 연결용 DataSource를 생성합니다. URL 미설정 시 기동 오류 방지를 위해 더미 DataSource를 반환합니다.
     *
     * @return Supabase 또는 더미 {@link DataSource}
     */
    private DataSource supabaseDataSource() {
        // 1. Supabase URL이 비어 있으면 기동 실패 방지를 위해 비풀링 더미 DataSource 반환
        if (url == null || url.isEmpty()) {
            // Return a non-pooling dummy datasource to prevent HikariCP eager connection failures
            org.springframework.jdbc.datasource.DriverManagerDataSource dummy = new org.springframework.jdbc.datasource.DriverManagerDataSource();
            dummy.setDriverClassName("org.postgresql.Driver");
            dummy.setUrl("jdbc:postgresql://localhost:5432/dummy");
            dummy.setUsername("dummy");
            dummy.setPassword("dummy");
            return dummy;
        }
        // 2. 원격 Supabase PostgreSQL 연결용 DataSource 빌드
        return DataSourceBuilder.create()
                .url(url)
                .username(username)
                .password(password)
                .driverClassName("org.postgresql.Driver")
                .build();
    }
 
    /**
     * 애플리케이션 기본 DataSource를 사용하는 Primary JdbcTemplate 빈을 등록합니다.
     *
     * @param dataSource Spring Boot가 구성한 기본 DataSource
     * @return 기본 {@link JdbcTemplate}
     */
    @Primary
    @Bean(name = "jdbcTemplate")
    public JdbcTemplate primaryJdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }
 
    /**
     * Supabase 데이터 동기화 전용 JdbcTemplate 빈을 등록합니다.
     *
     * @return Supabase용 {@link JdbcTemplate}
     */
    @Bean(name = "supabaseJdbcTemplate")
    public JdbcTemplate supabaseJdbcTemplate() {
        return new JdbcTemplate(supabaseDataSource());
    }
}
