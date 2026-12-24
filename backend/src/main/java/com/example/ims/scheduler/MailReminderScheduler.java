package com.example.ims.scheduler;

import com.example.ims.entity.MailDispatchHistory;
import com.example.ims.entity.MailTemplate;
import com.example.ims.repository.MailDispatchHistoryRepository;
import com.example.ims.repository.MailTemplateRepository;
import com.example.ims.service.EmailService;
import com.example.ims.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 미회신 메일 발송 이력을 점검하여 자동 리마인드 메일을 발송하고 지연 상태를 전환하는 스케줄러.
 * [주요 역할]
 * - 평일 오전 9시(Asia/Seoul)에 활성 메일 템플릿의 자동 리마인드 설정을 조회합니다.
 * - 발송 후 리마인드 주기가 경과한 PENDING 상태 이력에 대해 최대 횟수까지 자동 리마인드 메일을 발송합니다.
 * - 최대 리마인드 횟수 초과 시 이력을 OVERDUE 상태로 변경하고 품질 담당자(`ROLE_QUALITY`, `ROLE_QUALITY_TEAM`)에 지연 경보 알림을 생성합니다.
 * [트랜잭션/보안/성능 정책]
 * - `@Transactional` 범위 내에서 템플릿 조회, 이력 갱신 및 리마인드 이력 적재를 일괄 처리합니다.
 * - 알림 생성 실패 시에도 메일 상태 갱신 트랜잭션이 중단되지 않도록 개별 try-catch로 격리합니다.
 * [연관 컴포넌트] {@link MailTemplateRepository}, {@link MailDispatchHistoryRepository}, {@link EmailService}, {@link NotificationService}
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MailReminderScheduler {

    private final com.example.ims.service.RecipientGuard recipientGuard;
    private final MailTemplateRepository mailTemplateRepository;
    private final MailDispatchHistoryRepository mailDispatchHistoryRepository;
    private final EmailService emailService;
    private final NotificationService notificationService;

    /**
     * 평일 오전 9시(Asia/Seoul)마다 미회신(PENDING) 메일 발송 이력을 점검하여 자동 리마인드 발송 또는 지연(OVERDUE) 처리를 수행합니다.
     */
    // 평일 오전 9시 자동 리마인드 점검 및 발송 (Zero-Cost 정책)
    @Scheduled(cron = "0 0 9 * * MON-FRI", zone = "Asia/Seoul")
    @Transactional
    public void processAutoReminders() {
        log.info("[MailReminderScheduler] Starting auto-reminder check...");
        List<MailTemplate> activeTemplates = mailTemplateRepository.findByDeletedFalseOrderByUpdatedAtDesc();

        for (MailTemplate template : activeTemplates) {
            if (!Boolean.TRUE.equals(template.getAutoReminderEnabled())) {
                continue;
            }

            int intervalDays = template.getReminderIntervalDays() != null && template.getReminderIntervalDays() > 0
                    ? template.getReminderIntervalDays() : 3;
            int maxReminders = template.getMaxReminderCount() != null && template.getMaxReminderCount() > 0
                    ? template.getMaxReminderCount() : 2;

            LocalDateTime threshold = LocalDateTime.now().minusDays(intervalDays);

            List<MailDispatchHistory> pendingHistories = mailDispatchHistoryRepository
                    .findByStatusAndSentAtBefore("PENDING", threshold);

            for (MailDispatchHistory history : pendingHistories) {
                if (!template.getTemplateCode().equals(history.getTemplateCode())) {
                    continue;
                }

                int currentCount = history.getReminderCount() != null ? history.getReminderCount() : 0;

                if (currentCount < maxReminders) {
                    // Send Auto Reminder
                    int nextCount = currentCount + 1;
                    String subject = "[자동 리마인드 " + nextCount + "차] " + history.getSubject().replaceAll("^\\[.*?\\]\\s*", "");

                    java.util.List<String> recipients = recipientGuard.allowedForResend(
                            history.getManufacturer(), history.getRecipientEmail());
                    java.util.List<String> excluded = com.example.ims.service.RecipientGuard
                            .split(java.util.List.of(history.getRecipientEmail())).stream()
                            .filter(address -> !recipients.contains(address)).toList();
                    if (!excluded.isEmpty()) {
                        recipientGuard.notifyExcluded(history.getSentBy(), "자동 리마인드 " + history.getSourceNumber(), excluded);
                    }
                    if (recipients.isEmpty()) {
                        // 같은 알림이 날마다 반복되지 않도록 횟수는 올린다.
                        history.setReminderCount(nextCount);
                        mailDispatchHistoryRepository.save(history);
                        continue;
                    }
                    for (String recipient : recipients) {
                        emailService.sendCustomEmail(recipient, subject, history.getBody());
                    }
                    log.info("Sent auto-reminder {} for history id={}, domain={}",
                            nextCount, history.getId(), history.getDomain());

                    history.setReminderCount(nextCount);
                    mailDispatchHistoryRepository.save(history);

                    // Add auto-reminder history record
                    MailDispatchHistory reminderRecord = MailDispatchHistory.builder()
                            .domain(history.getDomain())
                            .sourceId(history.getSourceId())
                            .sourceNumber(history.getSourceNumber())
                            .templateCode(history.getTemplateCode())
                            .templateName(history.getTemplateName())
                            .manufacturer(history.getManufacturer())
                            .recipientEmail(String.join(", ", recipients))
                            .subject(subject)
                            .body(history.getBody())
                            .sentBy("SYSTEM_AUTO_REMINDER")
                            .sentAt(LocalDateTime.now())
                            .dispatchType("AUTO_REMINDER")
                            .reminderCount(nextCount)
                            .status("PENDING")
                            .isDeleted(false)
                            .build();
                    mailDispatchHistoryRepository.save(reminderRecord);

                } else {
                    // Overdue threshold reached
                    history.setStatus("OVERDUE");
                    mailDispatchHistoryRepository.save(history);

                    log.warn("Marked history id={} as OVERDUE after {} reminders", history.getId(), currentCount);

                    try {
                        for (String recipient : java.util.List.of("ROLE_QUALITY", "ROLE_QUALITY_TEAM")) {
                            notificationService.createNotification(
                                    "🚨 [제조사 회신 지연 경보] " + history.getSourceNumber(),
                                    "제조사(" + history.getManufacturer() + ")가 리마인드 " + currentCount + "회 발송 후에도 회신하지 않아 지연 상태로 전환되었습니다.",
                                    "MAIL_OVERDUE",
                                    null,
                                    recipient,
                                    null,
                                    "/claims"
                            );
                        }
                    } catch (Exception ex) {
                        log.error("Failed to create overdue notification", ex);
                    }
                }
            }
        }
        log.info("[MailReminderScheduler] Auto-reminder check completed.");
    }
}
