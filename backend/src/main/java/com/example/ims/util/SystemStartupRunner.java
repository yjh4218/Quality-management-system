package com.example.ims.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * [기능 정의] 애플리케이션 기동 직후 백그라운드에서 DB 연결 확인, 초기 데이터 시딩, 규제 데이터 초기화 및 캐시 웜업을 수행하는 러너.
 * [주요 역할]
 * - DB 연결 상태(`SELECT 1`) 및 초기 관리자 비밀번호 보안 상태를 점검합니다.
 * - {@link com.example.ims.service.SystemInitializationService}를 통해 필수 데이터 시딩/복구를 실행합니다.
 * - {@link com.example.ims.service.RegulatoryCrawlerService} 초기화 및 핵심 제품 JPA 쿼리 캐시 웜업을 수행합니다.
 * [트랜잭션/보안/성능 정책]
 * - `CompletableFuture.runAsync`로 비동기 실행하여 메인 스레드와 Tomcat 헬스 체크 포트 바인딩이 지연되지 않도록 합니다.
 * - 전역 try-catch로 감싸 기동 중 예외가 Render 등 운영 환경 크래시로 이어지지 않도록 보호합니다.
 * [연관 컴포넌트] {@link JdbcTemplate}, {@link com.example.ims.service.SystemInitializationService}, {@link com.example.ims.service.RegulatoryCrawlerService}, {@link com.example.ims.service.ProductService}
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(1)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "com.example.ims.util.SystemStartupRunner.enabled", havingValue = "true", matchIfMissing = true)
public class SystemStartupRunner implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;
    private final com.example.ims.service.SystemInitializationService initializationService;
    private final com.example.ims.service.RegulatoryCrawlerService regulatoryCrawlerService;
    @org.springframework.context.annotation.Lazy
    private final com.example.ims.service.ProductService productService;

    @org.springframework.beans.factory.annotation.Value("${ADMIN_INITIAL_PASSWORD:}")
    private String adminInitialPassword;

    @org.springframework.beans.factory.annotation.Value("${spring.datasource.url:}")
    private String dbUrl;

    /**
     * 스프링 부트 기동 시 백그라운드 비동기 스레드로 초기화 및 캐시 웜업 플로우를 시작합니다.
     *
     * @param args 커맨드라인 인자
     */
    @Override
    public void run(String... args) {
        // 운영(prod) 프로파일에서는 안전하지 않은 ADMIN_INITIAL_PASSWORD 설정 시 기동을 즉시 중단(Fail-Fast)합니다.
        initializationService.validateProdAdminPassword(adminInitialPassword);

        log.info(">>>> [SYSTEM STARTUP] Main thread starting. Using DB URL: {}", dbUrl);
        log.info(">>>> [SYSTEM STARTUP] Port listening will follow context refresh.");
        
        // Run in background to prevent blocking the main Spring context thread
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                log.info(">>>> [SYSTEM STARTUP] Starting Background Initialization Flow...");
                // 0. Pre-check: Ensure DB is reachable
                if (!isDatabaseReachable()) {
                    log.error(">>>> [SYSTEM STARTUP] [ERROR] Database is not reachable. Background tasks partially skipped.");
                }

                // 0.1 Security Check
                if (adminInitialPassword == null || adminInitialPassword.trim().isEmpty() || "admin".equals(adminInitialPassword)) {
                    log.warn(">>>> [SYSTEM STARTUP] [SECURITY] Insecure ADMIN_INITIAL_PASSWORD detected.");
                }

                initializationService.seedAndRepairData(adminInitialPassword);
                
                log.info(">>>> [SYSTEM STARTUP] Starting Regulatory Data Seeding...");
                regulatoryCrawlerService.init();
                
                // [성능 최적화] 콜드 스타트 제거를 위한 핵심 제품 쿼리 JPA 캐시 웜업(Warm-up)
                try {
                    log.info(">>>> [SYSTEM STARTUP] Warming up high-priority Product JPA query cache...");
                    var paged = productService.getProductsPaginated("admin", 0, 50);
                    if (paged != null && !paged.getContent().isEmpty()) {
                        productService.getProductById(paged.getContent().get(0).id(), "admin");
                    }
                    log.info(">>>> [SYSTEM STARTUP] [SUCCESS] Product JPA query cache warm-up completed.");
                } catch (Exception warmUpEx) {
                    log.warn(">>>> [SYSTEM STARTUP] Product warm-up skipped: {}", warmUpEx.getMessage());
                }

                log.info(">>>> [SYSTEM STARTUP] [SUCCESS] Background initialization complete.");
            } catch (Exception e) {
                log.error(">>>> [SYSTEM STARTUP] [CRITICAL] Background Flow error: {}", e.getMessage(), e);
            }
        });
        
        log.info(">>>> [SYSTEM STARTUP] Main thread released. Tomcat should now be listening for Health Checks.");
    }

    /**
     * 단순 쿼리(`SELECT 1`)를 실행하여 데이터베이스 연결 가능 여부를 확인합니다.
     *
     * @return DB 연결 정상 시 true, 예외 발생 시 false
     */
    private boolean isDatabaseReachable() {
        try {
            log.info(">>>> [SYSTEM STARTUP] Verifying database connection...");
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return true;
        } catch (Exception e) {
            log.error(">>>> [SYSTEM STARTUP] Database connection check failed! (URL might be wrong or Env Vars missing)");
            log.error(">>>> [SYSTEM STARTUP] Error details: {}", e.getMessage());
            return false;
        }
    }
}
