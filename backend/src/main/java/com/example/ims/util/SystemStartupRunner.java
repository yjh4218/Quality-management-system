package com.example.ims.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * [기능 정의] 애플리케이션 기동 직후 필수 초기화를 실행하고, 규제 데이터 초기화와 캐시 웜업을 백그라운드로 수행하는 러너.
 * [주요 역할]
 * - {@link com.example.ims.service.SystemInitializationService}를 동기로 실행합니다. 실패하면 기동이 중단됩니다.
 * - {@link com.example.ims.service.RegulatoryCrawlerService} 초기화와 제품 쿼리 캐시 웜업은 비동기로 실행합니다.
 * [연관 컴포넌트] {@link com.example.ims.service.SystemInitializationService}, {@link com.example.ims.service.RegulatoryCrawlerService}, {@link com.example.ims.service.ProductService}
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(1)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "com.example.ims.util.SystemStartupRunner.enabled", havingValue = "true", matchIfMissing = true)
public class SystemStartupRunner implements CommandLineRunner {

    private final com.example.ims.service.SystemInitializationService initializationService;
    private final com.example.ims.service.RegulatoryCrawlerService regulatoryCrawlerService;
    @org.springframework.context.annotation.Lazy
    private final com.example.ims.service.ProductService productService;

    @org.springframework.beans.factory.annotation.Value("${ADMIN_INITIAL_PASSWORD:}")
    private String adminInitialPassword;

    /**
     * 스프링 부트 기동 시 백그라운드 비동기 스레드로 초기화 및 캐시 웜업 플로우를 시작합니다.
     *
     * @param args 커맨드라인 인자
     */
    @Override
    public void run(String... args) {
        // 운영(prod) 프로파일에서는 안전하지 않은 ADMIN_INITIAL_PASSWORD 설정 시 기동을 즉시 중단(Fail-Fast)합니다.
        initializationService.validateProdAdminPassword(adminInitialPassword);

        if (adminInitialPassword == null || adminInitialPassword.trim().isEmpty() || "admin".equals(adminInitialPassword)) {
            log.warn(">>>> [SYSTEM STARTUP] [SECURITY] Insecure ADMIN_INITIAL_PASSWORD detected.");
        }

        // 필수 초기화는 동기로 실행한다. 실패하면 예외가 전파되어 기동이 중단된다.
        initializationService.seedAndRepairData(adminInitialPassword);

        // 외부 네트워크에 의존하는 규제 데이터 수집과 캐시 웜업은 백그라운드에서 실행하며, 실패해도 기동한다.
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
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
    }
}
