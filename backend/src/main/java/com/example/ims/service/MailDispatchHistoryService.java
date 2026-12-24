package com.example.ims.service;

import com.example.ims.entity.MailDispatchHistory;
import com.example.ims.entity.MailTemplate;
import com.example.ims.repository.MailDispatchHistoryRepository;
import com.example.ims.repository.MailTemplateRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <p>메일 발송 이력(MailDispatchHistory) 추적, 회신 리드타임 집계 및 수동 리마인드 관리 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 도메인/원천 문서별 메일 발송 이력 기록, 회신 완료 처리(자동/단건/동일 문서 일괄 완료), 기간별 이력 조회, 제조사별 회신 리드타임 통계 및 수동 리마인드 발송을 제공합니다.</li>
 *   <li>[주요 역할] 템플릿별 최대 보관 개수(Retention) 초과 시 오래된 이력 소프트 삭제, {@code mailHistoryStats} 캐시 관리, 60초 Rate Limiting 기반 중복 리마인드 방지를 수행합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 조회 메서드는 {@code @Transactional(readOnly = true)}, 상태 변경 메서드는 {@code @Transactional} 및 {@code @CacheEvict("mailHistoryStats")}를 적용하며, 리드타임 통계는 {@code @Cacheable(value = "mailHistoryStats", sync = true)}로 캐싱합니다.</li>
 *   <li>[연관 컴포넌트] {@link MailDispatchHistoryRepository}, {@link MailTemplateRepository}, {@link EmailService}</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MailDispatchHistoryService {

    private final RecipientGuard recipientGuard;
    private final MailDispatchHistoryRepository mailDispatchHistoryRepository;
    private final MailTemplateRepository mailTemplateRepository;
    private final EmailService emailService;

    // Rate Limiting (60초 제한) for Manual Reminder
    private final ConcurrentHashMap<Long, Long> reminderRateLimitMap = new ConcurrentHashMap<>();

    /**
     * 메일 발송 이력을 신규 저장하고 템플릿별 보관 개수 제한(Retention)을 적용합니다.
     *
     * @param domain         업무 도메인 (예: CLAIM, PRODUCTION_AUDIT)
     * @param sourceId       원천 문서 ID
     * @param sourceNumber   원천 문서 번호
     * @param templateCode   사용된 템플릿 코드
     * @param templateName   사용된 템플릿명
     * @param manufacturer   대상 제조사명
     * @param recipientEmail 수신자 이메일
     * @param subject        발송 메일 제목
     * @param body           발송 메일 본문
     * @param sentBy         발송자 계정명
     * @param dispatchType   발송 유형 (MANUAL/AUTO 등)
     * @param reminderCount  리마인드 누적 횟수
     * @return 저장된 메일 발송 이력 엔티티
     */
    @Transactional
    @CacheEvict(value = "mailHistoryStats", allEntries = true)
    public MailDispatchHistory recordDispatch(String domain,
                                              Long sourceId,
                                              String sourceNumber,
                                              String templateCode,
                                              String templateName,
                                              String manufacturer,
                                              String recipientEmail,
                                              String subject,
                                              String body,
                                              String sentBy,
                                              String dispatchType,
                                              Integer reminderCount) {
        MailDispatchHistory history = MailDispatchHistory.builder()
                .domain(domain)
                .sourceId(sourceId)
                .sourceNumber(sourceNumber)
                .templateCode(templateCode)
                .templateName(templateName)
                .manufacturer(manufacturer)
                .recipientEmail(recipientEmail)
                .subject(subject)
                .body(body)
                .sentBy(sentBy != null ? sentBy : "SYSTEM")
                .sentAt(LocalDateTime.now())
                .dispatchType(dispatchType != null ? dispatchType : "MANUAL")
                .reminderCount(reminderCount != null ? reminderCount : 0)
                .status("PENDING")
                .isDeleted(false)
                .build();

        MailDispatchHistory saved = mailDispatchHistoryRepository.save(history);

        // 보관 개수 제한 (Retention limit)
        int maxHistory = 20;
        if (templateCode != null && !templateCode.isEmpty()) {
            MailTemplate template = mailTemplateRepository.findByTemplateCodeAndDeletedFalse(templateCode).orElse(null);
            if (template != null && template.getMaxHistoryCount() != null && template.getMaxHistoryCount() > 0) {
                maxHistory = template.getMaxHistoryCount();
            }
        }

        enforceHistoryRetention(domain, sourceId, maxHistory);
        return saved;
    }

    private void enforceHistoryRetention(String domain, Long sourceId, int maxHistory) {
        List<MailDispatchHistory> activeHistories = mailDispatchHistoryRepository.findByDomainAndSourceIdOrderBySentAtAsc(domain, sourceId);
        int excess = activeHistories.size() - maxHistory;
        if (excess > 0) {
            for (int i = 0; i < excess; i++) {
                MailDispatchHistory old = activeHistories.get(i);
                old.setIsDeleted(true);
                mailDispatchHistoryRepository.save(old);
            }
            log.info("Enforced retention limit ({}): soft-deleted {} oldest mail histories for domain={}, sourceId={}",
                    maxHistory, excess, domain, sourceId);
        }
    }

    /**
     * 도메인 및 원천 ID 기준으로 대기(PENDING)/지연(OVERDUE) 상태의 발송 이력을 회신 완료 처리합니다.
     *
     * @param domain    업무 도메인
     * @param sourceId  원천 문서 ID
     * @param replyTime 회신 일시 (null 시 현재 시각)
     * @param remarks   비고
     */
    @Transactional
    @CacheEvict(value = "mailHistoryStats", allEntries = true)
    public void recordReply(String domain, Long sourceId, LocalDateTime replyTime, String remarks) {
        List<MailDispatchHistory> histories = mailDispatchHistoryRepository.findByDomainAndSourceIdOrderBySentAtDesc(domain, sourceId);
        boolean updated = false;
        LocalDateTime effectiveReplyTime = replyTime != null ? replyTime : LocalDateTime.now();
        for (MailDispatchHistory h : histories) {
            if ("PENDING".equals(h.getStatus()) || "OVERDUE".equals(h.getStatus())) {
                h.markAsReplied(effectiveReplyTime, remarks);
                mailDispatchHistoryRepository.save(h);
                updated = true;
                log.info("Recorded reply for mail history id={}, leadTimeHours={}", h.getId(), h.getLeadTimeHours());
            }
        }
        if (!updated) {
            log.debug("No PENDING/OVERDUE mail dispatch history found for domain={}, sourceId={}", domain, sourceId);
        }
    }

    /**
     * 특정 발송 이력을 회신 완료 처리하고 동일 문서에 연결된 미회신 이전 이력들도 일괄 완료 처리합니다.
     *
     * @param id      발송 이력 ID
     * @param remarks 회신 비고
     * @return 회신 완료 처리된 메일 발송 이력 엔티티
     * @throws EntityNotFoundException 이력이 존재하지 않는 경우
     */
    @Transactional
    @CacheEvict(value = "mailHistoryStats", allEntries = true)
    public MailDispatchHistory markRepliedById(Long id, String remarks) {
        MailDispatchHistory history = mailDispatchHistoryRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("메일 발송 이력을 찾을 수 없습니다: " + id));
        LocalDateTime now = LocalDateTime.now();
        history.markAsReplied(now, remarks);
        MailDispatchHistory saved = mailDispatchHistoryRepository.save(history);

        // 동일 문서(도메인 + 원천 ID)에 연결된 이전 미회신(PENDING, OVERDUE) 발송 건들도 함께 일괄 회신 완료 처리
        if (history.getDomain() != null && history.getSourceId() != null) {
            List<MailDispatchHistory> relatedList = mailDispatchHistoryRepository
                    .findByDomainAndSourceIdOrderBySentAtDesc(history.getDomain(), history.getSourceId());
            for (MailDispatchHistory item : relatedList) {
                if (!item.getId().equals(history.getId()) &&
                    ("PENDING".equals(item.getStatus()) || "OVERDUE".equals(item.getStatus()))) {
                    item.markAsReplied(now, remarks != null ? remarks : "동일 문서 회신 확인에 따른 일괄 완료 처리");
                    mailDispatchHistoryRepository.save(item);
                    log.info("Batch completed related mail history id={} for sourceNumber={}", item.getId(), item.getSourceNumber());
                }
            }
        }

        return saved;
    }

    /**
     * 특정 도메인 및 원천 문서 ID에 속한 발송 이력을 발송일시 내림차순으로 조회합니다.
     *
     * @param domain   업무 도메인
     * @param sourceId 원천 문서 ID
     * @return 발송 이력 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<MailDispatchHistory> getHistoriesByDomainAndSource(String domain, Long sourceId) {
        return mailDispatchHistoryRepository.findByDomainAndSourceIdOrderBySentAtDesc(domain, sourceId);
    }

    /**
     * 전체 메일 발송 이력을 발송일시 내림차순으로 조회합니다.
     *
     * @return 전체 발송 이력 목록
     */
    @Transactional(readOnly = true)
    public List<MailDispatchHistory> getAllHistories() {
        return mailDispatchHistoryRepository.findAll(
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "sentAt")
        );
    }

    /**
     * 기간 조건 또는 전체 조회 여부에 따라 메일 발송 이력을 조회합니다. (기본: 최근 3개월)
     *
     * @param startDate  조회 시작일 (YYYY-MM-DD)
     * @param endDate    조회 종료일 (YYYY-MM-DD)
     * @param includeAll true 시 기간 무관 전체 조회
     * @return 조건에 해당하는 발송 이력 목록
     */
    @Transactional(readOnly = true)
    public List<MailDispatchHistory> getAllHistories(String startDate, String endDate, boolean includeAll) {
        if (includeAll) {
            return getAllHistories();
        }
        java.time.LocalDate today = java.time.LocalDate.now();
        LocalDateTime startDt = today.minusMonths(3).atStartOfDay();
        LocalDateTime endDt = today.atTime(23, 59, 59, 999999999);
        boolean hasStart = startDate != null && !startDate.trim().isEmpty();
        boolean hasEnd = endDate != null && !endDate.trim().isEmpty();
        if (hasStart || hasEnd) {
            startDt = LocalDateTime.of(1900, 1, 1, 0, 0, 0);
            endDt = LocalDateTime.of(2999, 12, 31, 23, 59, 59);
            try {
                if (hasStart) startDt = java.time.LocalDate.parse(startDate.trim()).atStartOfDay();
                if (hasEnd) endDt = java.time.LocalDate.parse(endDate.trim()).atTime(23, 59, 59, 999999999);
            } catch (Exception ignored) {
            }
        }
        return mailDispatchHistoryRepository.findBySentAtBetweenOrderBySentAtDesc(startDt, endDt);
    }

    /**
     * 메일 발송 이력을 페이징 조회합니다.
     *
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 발송 이력 결과
     */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<MailDispatchHistory> getHistoriesPaged(org.springframework.data.domain.Pageable pageable) {
        return mailDispatchHistoryRepository.findAll(pageable);
    }

    /**
     * 제조사별 평균 회신 리드타임 통계를 조회합니다. (캐시 적용: {@code mailHistoryStats})
     *
     * @return 제조사별 리드타임 통계 Projection 목록
     */
    @Transactional(readOnly = true)
    @Cacheable(value = "mailHistoryStats", sync = true)
    public List<MailDispatchHistoryRepository.ManufacturerLeadTimeStatsProjection> getManufacturerLeadTimeStats() {
        return mailDispatchHistoryRepository.getManufacturerLeadTimeStats();
    }

    /**
     * 기존 발송 이력에 대해 60초 Rate Limiting 검증 후 수동 리마인드 메일을 재발송하고 신규 이력을 기록합니다.
     *
     * @param historyId     원본 발송 이력 ID
     * @param requesterName 리마인드 요청자 계정명
     * @return 신규 생성된 리마인드 발송 이력 엔티티
     * @throws EntityNotFoundException 원본 이력이 존재하지 않는 경우
     * @throws IllegalStateException   60초 이내 중복 리마인드 요청인 경우
     */
    @Transactional
    @CacheEvict(value = "mailHistoryStats", allEntries = true)
    public MailDispatchHistory sendManualReminder(Long historyId, String requesterName) {
        MailDispatchHistory origin = mailDispatchHistoryRepository.findById(historyId)
                .orElseThrow(() -> new EntityNotFoundException("발송 이력을 찾을 수 없습니다: " + historyId));

        // Rate limiting 방어 (최소 60초 간격)
        long now = System.currentTimeMillis();
        Long lastSent = reminderRateLimitMap.get(historyId);
        if (lastSent != null && (now - lastSent) < 60_000L) {
            long remainingSec = (60_000L - (now - lastSent)) / 1000L;
            throw new IllegalStateException("리마인드 메일은 1분에 1회만 발송 가능합니다. (" + remainingSec + "초 후 재시도 가능)");
        }

        int nextReminderCount = (origin.getReminderCount() != null ? origin.getReminderCount() : 0) + 1;
        String reminderSubject = "[리마인드 " + nextReminderCount + "차] " + origin.getSubject().replaceAll("^\\[리마인드 \\d+차\\]\\s*", "");

        // 보내기 직전에 수신자를 다시 확인한다.
        java.util.List<String> recipients = recipientGuard.allowedForResend(origin.getManufacturer(), origin.getRecipientEmail());
        java.util.List<String> excluded = RecipientGuard.split(java.util.List.of(origin.getRecipientEmail())).stream()
                .filter(address -> !recipients.contains(address)).toList();
        if (!excluded.isEmpty()) {
            recipientGuard.notifyExcluded(origin.getSentBy(), "리마인드 " + origin.getSourceNumber(), excluded);
        }
        if (recipients.isEmpty()) {
            throw new IllegalStateException("등록된 담당자가 아닌 주소여서 다시 보내지 않았습니다.");
        }

        // 메일 발송
        for (String recipient : recipients) {
            emailService.sendCustomEmail(recipient, reminderSubject, origin.getBody());
        }
        reminderRateLimitMap.put(historyId, now);

        // 원본 이력의 리마인드 횟수 갱신
        origin.setReminderCount(nextReminderCount);
        mailDispatchHistoryRepository.save(origin);

        // 신규 리마인드 발송 이력 기록
        MailDispatchHistory reminderRecord = MailDispatchHistory.builder()
                .domain(origin.getDomain())
                .sourceId(origin.getSourceId())
                .sourceNumber(origin.getSourceNumber())
                .templateCode(origin.getTemplateCode())
                .templateName(origin.getTemplateName())
                .manufacturer(origin.getManufacturer())
                .recipientEmail(String.join(", ", recipients))
                .subject(reminderSubject)
                .body(origin.getBody())
                .sentBy(requesterName != null ? requesterName : "SYSTEM")
                .sentAt(LocalDateTime.now())
                .dispatchType("MANUAL_REMINDER")
                .reminderCount(nextReminderCount)
                .status("PENDING")
                .isDeleted(false)
                .build();

        return mailDispatchHistoryRepository.save(reminderRecord);
    }
}
