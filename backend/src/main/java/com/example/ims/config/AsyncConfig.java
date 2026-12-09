package com.example.ims.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 이메일 비동기 발송 및 기타 백엔드 비동기 작업을 제어하는 스레드 풀 설정 클래스입니다.
 * new Thread().start() 방식의 무분별한 스레드 생성을 제한하고, 스레드를 풀(Pool)로 관리하여
 * 시스템 메모리 부족(OOM) 및 서버 다운을 안전하게 방지합니다.
 */
@Configuration
@EnableAsync
@lombok.RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class AsyncConfig implements org.springframework.scheduling.annotation.AsyncConfigurer {

    private final org.springframework.beans.factory.ObjectProvider<com.example.ims.service.BugReportService> bugReportServiceProvider;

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
