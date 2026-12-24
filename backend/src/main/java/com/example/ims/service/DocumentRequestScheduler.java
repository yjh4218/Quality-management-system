package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.CustomDocumentTypeRepository;
import com.example.ims.repository.DocumentRequirementRepository;
import com.example.ims.repository.DocumentRequestLogRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ManufacturerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * <p>마스터 품목 필수 서류 자동 요청 스케줄러.</p>
 * <ul>
 *   <li>[기능 정의] 매일 새벽 2시(cron: 0 0 2 * * *)에 누락된 서류 요구조건 동기화, 신규/도래 대상 이메일 발송, 7일 미회신 리마인드 및 연체(OVERDUE) 전환을 자동 수행합니다.</li>
 *   <li>[주요 역할] 3단계 배치 파이프라인(요구조건 동기화 → 예정 요청 발송 → 리마인드 및 연체 상태 일괄 갱신)을 오케스트레이션하고 실패 시 버그 리포트를 등록합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] {@code @Transactional} 단일 배치로 실행되며, 경량 Projection 쿼리({@code findScheduledTargetProjections}), 회사 이메일 캐싱, 단일 UPDATE 쿼리({@code markOverdueRequirements})로 N+1 및 대량 메모리 로딩을 방지합니다. 더미 이메일(@example.com 등)은 발송에서 제외합니다.</li>
 *   <li>[연관 컴포넌트] {@link DocumentRequestService}, {@link DocumentRequirementRepository}, {@link DocumentRequestLogRepository}, {@link BugReportService}</li>
 * </ul>
 */
@Component
public class DocumentRequestScheduler {

    private static final Logger log = LoggerFactory.getLogger(DocumentRequestScheduler.class);

    private final DocumentRequestService requestService;
    private final DocumentRequirementRepository requirementRepository;
    private final DocumentRequestLogRepository requestLogRepository;
    private final CustomDocumentTypeRepository customDocumentTypeRepository;
    private final ProductRepository productRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final com.example.ims.repository.UserRepository userRepository;
    private final BugReportService bugReportService;
    private final RecipientGuard recipientGuard;

    /**
     * 스케줄러 생성자 의존성 주입.
     *
     * @param requestService             서류 요청 서비스
     * @param requirementRepository      서류 요구조건 리포지토리
     * @param requestLogRepository       서류 요청 로그 리포지토리
     * @param customDocumentTypeRepository 커스텀 서류 유형 리포지토리
     * @param productRepository          품목 리포지토리
     * @param manufacturerRepository     제조사 리포지토리
     * @param userRepository             사용자 리포지토리
     * @param bugReportService           버그 리포트 서비스
     */
    public DocumentRequestScheduler(
            DocumentRequestService requestService,
            DocumentRequirementRepository requirementRepository,
            DocumentRequestLogRepository requestLogRepository,
            CustomDocumentTypeRepository customDocumentTypeRepository,
            ProductRepository productRepository,
            ManufacturerRepository manufacturerRepository,
            com.example.ims.repository.UserRepository userRepository,
            BugReportService bugReportService,
            RecipientGuard recipientGuard) {
        this.requestService = requestService;
        this.requirementRepository = requirementRepository;
        this.requestLogRepository = requestLogRepository;
        this.customDocumentTypeRepository = customDocumentTypeRepository;
        this.productRepository = productRepository;
        this.manufacturerRepository = manufacturerRepository;
        this.userRepository = userRepository;
        this.bugReportService = bugReportService;
        this.recipientGuard = recipientGuard;
    }

    /**
     * 매일 새벽 2시 크론 스케줄링 실행
     */
    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public void runDocumentSchedulingTask() {
        log.info("[SCHEDULE] Starting scheduled document request management task...");

        try {
            // 1단계: 신규 마스터 제품/제조사 요구조건(Requirements) 자동 누락 스캔 및 동기화
            syncDocumentRequirements();

            // 2단계: 신규/주기 도래 대상 필수서류 이메일 발송 (N+1 및 findAll 제거 전용 쿼리)
            processScheduledRequests();

            // 3단계: 리마인드 발송 및 기한 경과(OVERDUE) 전환 처리 (전용 쿼리 사용)
            processRemindersAndOverdues();

            log.info("[SCHEDULE] Scheduled document request management task completed successfully.");
        } catch (Exception e) {
            log.error("[SCHEDULE] Scheduled document request management task failed: {}", e.getMessage(), e);
            try {
                bugReportService.submitReport(com.example.ims.entity.BugReport.builder()
                        .reporterUsername("SYSTEM_SCHEDULER")
                        .screenName("DocumentRequestScheduler")
                        .description("필수서류 자동 요청 스케줄러 실패: " + e.getMessage())
                        .errorCategory("SCHEDULER_ERROR")
                        .build());
            } catch (Exception reportEx) {
                log.error("[SCHEDULE] Failed to submit bug report for scheduler error: {}", reportEx.getMessage());
            }
        }
    }

    /**
     * 마스터 품목 및 제조사에 설정된 신규 서류 요구조건을 사전 동기화하여 PENDING 레코드를 적재합니다.
     */
    private void syncDocumentRequirements() {
        // 모든 마스터 품목 연동
        List<Product> masterProducts = productRepository.findByIsMasterTrue();
        for (Product prod : masterProducts) {
            try {
                requestService.initializeMasterProductRequirements(prod);
            } catch (Exception e) {
                log.error("Failed to sync requirement for product ID {}: {}", prod.getId(), e.getMessage());
            }
        }

        // 모든 활성 제조사에 대해 커스텀 제조사 서류 연동
        List<CustomDocumentType> customTypes = customDocumentTypeRepository.findByIsActiveTrue();
        for (CustomDocumentType ct : customTypes) {
            try {
                requestService.initializeCustomRequirementsForAllTargets(ct);
            } catch (Exception e) {
                log.error("Failed to sync custom requirements for type {}: {}", ct.getName(), e.getMessage());
            }
        }
    }

    /**
     * 신규 등록(PENDING) 또는 연체(OVERDUE) 또는 다음 기한 도래 대상을 경량 Projection 쿼리로 가져와 이메일 발송
     */
    private void processScheduledRequests() {
        List<DocumentRequirementRepository.ScheduledDocumentTargetProjection> targets =
                requirementRepository.findScheduledTargetProjections(
                        List.of(DocumentStatus.PENDING, DocumentStatus.OVERDUE),
                        LocalDate.now()
                );

        Map<String, String> companyFallbackEmailCache = new HashMap<>();
        int sentCount = 0;
        int skippedCount = 0;
        int failedCount = 0;

        for (DocumentRequirementRepository.ScheduledDocumentTargetProjection target : targets) {
            if (target.getStatus() == DocumentStatus.FULFILLED) {
                continue;
            }

            String recipientEmail = getRecipientEmail(target, companyFallbackEmailCache);
            if (recipientEmail != null && !recipientEmail.trim().isEmpty()) {
                String cleanEmail = recipientEmail.trim();
                if (cleanEmail.endsWith("@example.com") || cleanEmail.endsWith("@test.com") || cleanEmail.contains("example.com")) {
                    skippedCount++;
                    log.debug("[SCHEDULE] Recipient is dummy email, skipping request: {}, ReqId={}", cleanEmail, target.getId());
                    continue;
                }
                try {
                    requestService.sendEmailRequest(target, cleanEmail);
                    sentCount++;
                    log.debug("[SCHEDULE] Document request email sent successfully to: {}, ReqId={}", cleanEmail, target.getId());
                } catch (Exception e) {
                    failedCount++;
                    log.error("[SCHEDULE] Failed to send document request email to: {}, ReqId={}: {}", cleanEmail, target.getId(), e.getMessage());
                }
            } else {
                skippedCount++;
                log.debug("[SCHEDULE] Recipient email is empty for requirement ID: {}", target.getId());
            }
        }

        log.info("[SCHEDULE] Document request processing summary: Total targets={}, Sent={}, Skipped (Dummy/No email)={}, Failed={}",
                targets.size(), sentCount, skippedCount, failedCount);
    }

    /**
     * 발송 7일 이후 미회신 건에 대한 1회성 리마인드 및 기한 초과(OVERDUE) 상태 자동 갱신을 수행합니다.
     */
    private void processRemindersAndOverdues() {
        LocalDateTime sevenDaysAgo = LocalDateTime.now().minusDays(7);

        // 1. 리마인드 처리 (7일 전 요청되었으며 아직 리마인드 횟수가 0회인 것)
        List<DocumentRequestLog> activeLogs = requestLogRepository
                .findByRequestedAtBeforeAndReminderCount(sevenDaysAgo, 0);

        for (DocumentRequestLog logEntity : activeLogs) {
            if (logEntity.getUploadedAt() == null) {
                Optional<DocumentRequirement> reqOpt = requirementRepository.findById(logEntity.getRequirementId());
                if (reqOpt.isPresent() && reqOpt.get().getStatus() == DocumentStatus.REQUESTED) {
                    DocumentRequirement req = reqOpt.get();
                    String recipientEmail = logEntity.getEmailSentTo();
                    String manufacturerName = requestService.manufacturerNameOf(req);
                    if (recipientEmail != null) {
                        List<String> allowed = recipientGuard.allowedForResend(manufacturerName, recipientEmail);
                        List<String> excluded = RecipientGuard.split(List.of(recipientEmail)).stream()
                                .filter(address -> !allowed.contains(address)).toList();
                        if (!excluded.isEmpty()) {
                            recipientGuard.notifyExcluded(null, "서류 제출 요청 리마인드 (서류 ID " + req.getId() + ")",
                                    excluded);
                        }
                        if (allowed.isEmpty()) {
                            // 같은 알림이 날마다 반복되지 않도록 횟수는 올린다.
                            logEntity.setReminderCount(logEntity.getReminderCount() + 1);
                            requestLogRepository.save(logEntity);
                            continue;
                        }
                        recipientEmail = String.join(",", allowed);
                    }
                    try {
                        requestService.sendEmailRequest(req, recipientEmail);
                        logEntity.setReminderCount(logEntity.getReminderCount() + 1);
                        requestLogRepository.save(logEntity);
                        log.info("[SCHEDULE-REMINDER] Reminder document request email resent, ReqId={}", req.getId());
                    } catch (Exception e) {
                        log.error("[SCHEDULE-REMINDER] Failed to resend reminder email: {}", e.getMessage());
                    }
                }
            }
        }

        // 2. 기한 경과(OVERDUE) 상태 일괄 갱신 (단일 UPDATE 쿼리로 N+1 및 EntityGraph 로딩 제거)
        int overdueUpdated = requirementRepository.markOverdueRequirements(
                DocumentStatus.REQUESTED,
                DocumentStatus.OVERDUE,
                LocalDate.now()
        );
        if (overdueUpdated > 0) {
            log.info("[SCHEDULE-OVERDUE] Updated {} overdue requirements to OVERDUE status.", overdueUpdated);
        }
    }

    /**
     * Projection 정보에서 제조사 이메일 또는 동일 회사 소속 활성 사용자 이메일(캐시 활용)을 조회합니다.
     *
     * @param target                    서류 요청 대상 Projection
     * @param companyFallbackEmailCache 회사명별 대체 이메일 캐시 맵
     * @return 수신자 이메일 (없으면 null 또는 빈 문자열)
     */
    private String getRecipientEmail(DocumentRequirementRepository.ScheduledDocumentTargetProjection target,
                                     Map<String, String> companyFallbackEmailCache) {
        if (target.getManufacturerEmail() != null && !target.getManufacturerEmail().trim().isEmpty()) {
            return target.getManufacturerEmail().trim();
        }
        String mfrName = target.getManufacturerName();
        if (mfrName == null || mfrName.isBlank()) {
            return null;
        }
        return companyFallbackEmailCache.computeIfAbsent(mfrName, name -> {
            List<User> users = userRepository.findByCompanyName(name);
            for (User u : users) {
                if (u.getEmail() != null && !u.getEmail().trim().isEmpty() && u.isEnabled()) {
                    return u.getEmail().trim();
                }
            }
            return "";
        });
    }
}
