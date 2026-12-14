package com.example.ims.scheduler;

import com.example.ims.service.AccessLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * [기능 정의] 트래픽성 접속/페이지 로그의 보존 기간 만료 데이터를 자동 정리하는 스케줄러.
 * [주요 역할]
 * - Supabase 500MB 무료 티어 용량 보호를 위해 설정된 보존 기간(기본 90일)이 경과한 AccessLog 및 PageLog를 주기적으로 삭제합니다.
 * - 설정 플래그(`app.log.cleanup-enabled`)를 통해 운영 환경별 실행 여부를 제어합니다.
 * [트랜잭션/보안/성능 정책]
 * - GMP 및 ISO 13485 규제 대상인 감사 로그(AuditLog)는 절대 삭제하지 않으며 영구 불변 보존합니다.
 * - 스케줄러 내부 예외 발생 시 애플리케이션 전체에 영향을 주지 않도록 예외를 포착해 로그로 기록합니다.
 * [연관 컴포넌트] {@link AccessLogService}
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccessLogRetentionScheduler {

    private final AccessLogService accessLogService;

    @Value("${app.log.retention-days:90}")
    private int retentionDays;

    @Value("${app.log.cleanup-enabled:true}")
    private boolean cleanupEnabled;

    /**
     * 설정된 크론 주기(기본 매일 새벽 3시 30분)에 따라 보존 기간이 경과한 트래픽 로그를 자동 정리합니다.
     */
    @Scheduled(cron = "${app.log.cleanup-cron:0 30 3 * * *}")
    public void runAccessLogCleanup() {
        // 1. 설정 플래그가 false인 경우 정리 스케줄 실행 스킵
        if (!cleanupEnabled) {
            log.info("[ACCESS-LOG RETENTION] Log cleanup is disabled by configuration (app.log.cleanup-enabled=false).");
            return;
        }

        try {
            // 2. 보존 기간(기본 90일) 기준 시각 계산 및 만료된 트래픽 로그 일괄 삭제
            LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
            log.info("[ACCESS-LOG RETENTION] Starting access log cleanup for records older than {} days (cutoff: {})", retentionDays, cutoffDate);

            int deletedCount = accessLogService.purgeExpiredLogs(cutoffDate);
            log.info("[ACCESS-LOG RETENTION] Completed. Cleaned up {} expired access/page view logs.", deletedCount);
        } catch (Exception e) {
            // 3. 스케줄러 예외 격리 (다른 배치나 애플리케이션 기동에 영향 차단)
            log.error("[ACCESS-LOG RETENTION ERROR] Failed to clean up expired access logs: {}", e.getMessage(), e);
        }
    }
}
