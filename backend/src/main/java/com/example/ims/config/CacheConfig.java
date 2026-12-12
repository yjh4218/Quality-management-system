package com.example.ims.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/**
 * [기능 정의] 기준정보, 대시보드 통계, 대용량 문서 등을 위한 인메모리 Caffeine 캐시 설정 클래스입니다.
 *
 * [주요 역할]
 * - `@EnableCaching`을 활성화하고 도메인별 TTL 및 최대 엔트리 수가 격리된 `CaffeineCacheManager`를 구성합니다.
 * - 동적 메뉴(`dynamicMenusTree`), 사양서 바이너리(`spec_pdf`, `spec_excel`), 마스터 데이터(`brands`, `manufacturers` 등), 대시보드(`dashboard`, `dashboard_stats`) 캐시 풀을 등록합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - 무거운 DB 반복 조회를 제거하고 응답 속도를 단축하며, 캐시별 `maximumSize` 및 `expireAfterWrite` 제한으로 인메모리 OOM을 방지합니다.
 * - `recordStats()`를 활성화하여 캐시 적중률 모니터링을 지원합니다.
 *
 * [연관 컴포넌트]
 * - Spring Cache 추상화(`@Cacheable`, `@CacheEvict`)를 사용하는 서비스 계층 전반
 */
@Configuration
@EnableCaching
public class CacheConfig {

    /**
     * 도메인별 용량 및 만료 정책(TTL)이 격리된 `CaffeineCacheManager` 빈을 생성합니다.
     *
     * @return 커스텀 캐시 풀과 기본 캐시 정책이 등록된 `CacheManager`
     */
    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        // 동적 캐시 생성을 허용하여 정의된 모든 @Cacheable 어노테이션이 안전하게 동작하도록 지원
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .initialCapacity(50)
                .maximumSize(1000)
                .expireAfterWrite(10, TimeUnit.MINUTES)
                .recordStats());

        // 동적 메뉴 트리 캐시 (메뉴 변경 시 즉시 갱신, 기본 30분)
        cacheManager.registerCustomCache("dynamicMenusTree", Caffeine.newBuilder()
                .initialCapacity(5)
                .maximumSize(20)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        // 대용량 바이너리 문서(PDF/Excel) 전용 격리 캐시 풀 (메모리 과부하 방지: 최대 50건, 30분)
        cacheManager.registerCustomCache("spec_pdf", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(50)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("spec_excel", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(50)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        // 제조사 평가 템플릿 마스터 캐시 (최대 20건, 1시간)
        cacheManager.registerCustomCache("audit_templates", Caffeine.newBuilder()
                .initialCapacity(5)
                .maximumSize(20)
                .expireAfterWrite(1, TimeUnit.HOURS)
                .recordStats()
                .build());

        // 제품 단건 상세 조회 전용 캐시 풀 (최대 500건, 10분)
        cacheManager.registerCustomCache("product_detail", Caffeine.newBuilder()
                .initialCapacity(50)
                .maximumSize(500)
                .expireAfterWrite(10, TimeUnit.MINUTES)
                .recordStats()
                .build());

        // 대시보드 및 통계 전용 격리 캐시 풀 (HF 인메모리 OOM 방지: 최대 100건, 5분)
        cacheManager.registerCustomCache("dashboard", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(100)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("dashboard_stats", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(100)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats()
                .build());

        // LOT PPM 통계 전용 캐시 풀 (최대 100건, 5분)
        cacheManager.registerCustomCache("lot_ppm_analysis", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(100)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats()
                .build());

        // 기준정보 마스터 데이터 전용 캐시 풀 (TTL 30분)
        cacheManager.registerCustomCache("brands", Caffeine.newBuilder()
                .initialCapacity(20)
                .maximumSize(200)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("manufacturers", Caffeine.newBuilder()
                .initialCapacity(20)
                .maximumSize(200)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("salesChannels", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(100)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("packagingMaterials", Caffeine.newBuilder()
                .initialCapacity(50)
                .maximumSize(500)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("packagingTemplates", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(100)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("bomCategories", Caffeine.newBuilder()
                .initialCapacity(20)
                .maximumSize(100)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats()
                .build());

        // 대시보드 요약 및 통계 전용 캐시 풀 (사용자/제조사별 격리, 최대 100건, 5분)
        cacheManager.registerCustomCache("dashboard", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(100)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats()
                .build());

        cacheManager.registerCustomCache("dashboard_stats", Caffeine.newBuilder()
                .initialCapacity(10)
                .maximumSize(100)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats()
                .build());

        return cacheManager;
    }
}
