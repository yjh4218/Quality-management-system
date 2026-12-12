package com.example.ims.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * [기능 정의] 비동기 작업 실행 및 비동기 예외 전파를 제어하는 스레드 풀 설정 클래스입니다.
 *
 * [주요 역할]
 * - 이메일 발송(`mailExecutor`, `mailTaskExecutor`) 및 감사 로그(`auditExecutor`)용 격리된 스레드 풀 빈을 제공합니다.
 * - 비동기 메서드(`@Async`) 실행 중 발생한 미처리 예외를 가로채 로그에 기록하고 `BugReportService`로 자동 버그 리포트를 등록합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - 무분별한 스레드 생성을 제한하여 OOM 및 서버 다운을 방지합니다.
 * - 모든 풀에 `CallerRunsPolicy`를 적용하여 큐 포화 시 호출 스레드에서 직접 실행함으로써 작업 유실을 방지합니다.
 * - 종료 시 `waitForTasksToCompleteOnShutdown(true)`를 통해 진행 중인 작업의 안전한 완료를 대기합니다.
 *
 * [연관 컴포넌트]
 * - `com.example.ims.service.BugReportService` (ObjectProvider를 통한 지연 조회로 순환 참조 방지)
 */
@Configuration
@EnableAsync
@lombok.RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class AsyncConfig implements org.springframework.scheduling.annotation.AsyncConfigurer {

    private final org.springframework.beans.factory.ObjectProvider<com.example.ims.service.BugReportService> bugReportServiceProvider;

    /**
     * 비동기 작업(`@Async`) 중 발생한 미처리 예외를 처리하는 핸들러를 반환합니다.
     *
     * @return 로그 기록 및 `BugReportService` 자동 장애 리포트 생성을 수행하는 `AsyncUncaughtExceptionHandler`
     */
    @Override
    public org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (throwable, method, params) -> {
            log.error("Async execution error in method {}: {}", method.getName(), throwable.getMessage(), throwable);
            try {
                com.example.ims.service.BugReportService bugReportService = bugReportServiceProvider.getIfAvailable();
                if (bugReportService != null) {
                    com.example.ims.entity.BugReport report = com.example.ims.entity.BugReport.builder()
                            .screenName("ASYNC:" + method.getName())
                            .errorCategory("ASYNC_TASK")
                            .severity("HIGH")
                            .description("[비동기 백그라운드 작업 오류] " + method.getName() + ": " + throwable.getMessage())
                            .serverError(throwable.getClass().getName() + ": " + throwable.getMessage())
                            .steps("Method: " + method.getDeclaringClass().getSimpleName() + "." + method.getName())
                            .reporterUsername("SYSTEM_ASYNC")
                            .build();
                    bugReportService.submitReport(report);
                }
            } catch (Exception ex) {
                log.warn("Failed to submit bug report for async error: {}", ex.getMessage());
            }
        };
    }

    /**
     * 기본 메일 발송용 비동기 스레드 풀(`mailExecutor`, Primary)을 생성합니다.
     * Core 5, Max 10, Queue 100, 종료 대기 10초 및 `CallerRunsPolicy`가 적용됩니다.
     *
     * @return 설정이 완료된 `ThreadPoolTaskExecutor` 인스턴스
     */
    @Bean(name = "mailExecutor")
    @org.springframework.context.annotation.Primary
    public Executor mailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 기본 활성 스레드 수
        executor.setCorePoolSize(5);
        // 최대 활성 스레드 수
        executor.setMaxPoolSize(10);
        // 큐 용량 (메일 발송 작업 대기열)
        executor.setQueueCapacity(100);
        // 스레드 이름 접두사
        executor.setThreadNamePrefix("QMS-Mail-Executor-");
        // 시스템 종료 시 대기 중인 작업 완료 대기 설정
        executor.setWaitForTasksToCompleteOnShutdown(true);
        // 대기 시간 최대 10초 설정
        executor.setAwaitTerminationSeconds(10);
        // [안정성] 큐 포화 시 요청 스레드에서 직접 실행하여 작업 유실 방지
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }

    /**
     * 보조 메일 작업용 비동기 스레드 풀(`mailTaskExecutor`)을 생성합니다.
     * Core 2, Max 4, Queue 200, 종료 대기 10초 및 `CallerRunsPolicy`가 적용됩니다.
     *
     * @return 설정이 완료된 `ThreadPoolTaskExecutor` 인스턴스
     */
    @Bean(name = "mailTaskExecutor")
    public Executor mailTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("QMS-Mail-Task-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }

    /**
     * 감사 및 이력 기록용 비동기 스레드 풀(`auditExecutor`)을 생성합니다.
     * Core 3, Max 8, Queue 200, 종료 대기 5초 및 `CallerRunsPolicy`가 적용됩니다.
     *
     * @return 설정이 완료된 `ThreadPoolTaskExecutor` 인스턴스
     */
    @Bean(name = "auditExecutor")
    public Executor auditExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(3);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("QMS-Audit-Executor-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        // [안정성] 큐 포화 시 요청 스레드에서 직접 실행하여 작업 유실 방지
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
