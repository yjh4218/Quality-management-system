package com.example.ims.scheduler;

import com.example.ims.service.AccessLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * [Supabase 500MB 무료 티어 용량 보호 스케줄러]
 * 단순 트래픽성 AccessLog 및 PageLog에 대해 보존 기간(기본 90일) 경과 레코드를 주기적으로 자동 정리합니다.
 * ※ GMP 및 ISO 13485 규제 대상인 AuditLog는 절대 삭제하지 않으며 불변 보존됩니다.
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
     * 매일 새벽 3시 30분에 오래된 트래픽 로그를 자동 정리합니다.
     */
    @Scheduled(cron = "${app.log.cleanup-cron:0 30 3 * * *}")
    public void runAccessLogCleanup() {
        if (!cleanupEnabled) {
            log.info("[ACCESS-LOG RETENTION] Log cleanup is disabled by configuration (app.log.cleanup-enabled=false).");
            return;
        }

        try {
            LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
            log.info("[ACCESS-LOG RETENTION] Starting access log cleanup for records older than {} days (cutoff: {})", retentionDays, cutoffDate);

            int deletedCount = accessLogService.purgeExpiredLogs(cutoffDate);
            log.info("[ACCESS-LOG RETENTION] Completed. Cleaned up {} expired access/page view logs.", deletedCount);
        } catch (Exception e) {
            log.error("[ACCESS-LOG RETENTION ERROR] Failed to clean up expired access logs: {}", e.getMessage(), e);
        }
    }
}
