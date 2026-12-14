package com.example.ims.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 대용량 감사 로그 관리를 위한 자동 아카이빙 스케줄러 컴포넌트입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 시스템 부하가 적은 새벽 시간대(매일 03:00)에 6개월 이상 경과한 감사 로그를 아카이브 테이블로 복제 보존합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>크론 스케줄({@code 0 0 3 * * *})에 따른 정기 아카이빙 작업 실행</li>
 *   <li>아카이빙 실패 시 {@link BugReportService}를 통한 자동 장애 리포트 등록</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>트랜잭션 경계는 위임 대상인 {@link AuditLogService#archiveOldLogs()}에서 관리</li>
 *   <li>스케줄러 예외 발생 시 애플리케이션 중단 없이 로그 기록 및 버그 리포트로 장애 전파</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link AuditLogService}, {@link BugReportService}</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditLogArchiverScheduler {

    private final AuditLogService auditLogService;
    private final BugReportService bugReportService;

    /**
     * 매일 새벽 3시에 6개월 이상 된 감사 로그를 아카이빙 테이블로 복제합니다.
     * 크론 표현식: 초 분 시 일 월 요일 (실패 시 시스템 버그 리포트 자동 생성)
     */
    @Scheduled(cron = "0 0 3 * * *")
    public void runArchivingTask() {
        log.info("[SCHEDULE] Starting scheduled audit log archiving task...");
        try {
            // 1. 6개월 이상 경과한 감사 로그 아카이브 이관 실행
            auditLogService.archiveOldLogs();
            log.info("[SCHEDULE] Scheduled audit log archiving task completed successfully.");
        } catch (Exception e) {
            // 2. 아카이빙 실패 시 장애 추적을 위한 시스템 버그 리포트 자동 등록
            log.error("[SCHEDULE] Scheduled audit log archiving task failed: {}", e.getMessage());
            try {
                bugReportService.submitReport(com.example.ims.entity.BugReport.builder()
                        .reporterUsername("SYSTEM_SCHEDULER")
                        .screenName("AuditLogArchiverScheduler")
                        .description("감사 로그 아카이빙 스케줄러 실패: " + e.getMessage())
                        .errorCategory("SCHEDULER_ERROR")
                        .build());
            } catch (Exception reportEx) {
                // 버그 리포트 저장 자체의 실패는 로깅 후 스케줄러 스레드 보호
                log.error("[SCHEDULE] Failed to submit bug report for scheduler error: {}", reportEx.getMessage());
            }
        }
    }
}
