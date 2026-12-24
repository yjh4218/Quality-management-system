package com.example.ims.event;

import java.util.Collections;
import java.util.List;
import com.example.ims.repository.NotificationSettingRepository;
import com.example.ims.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * [기능 정의] {@link NotificationEvent}를 수신하여 설정된 대상 역할(Role)별로 알림을 비동기 생성하는 이벤트 리스너.
 * [주요 역할]
 * - `eventType` 우선 매칭 후 미발견 시 `sourceDomain` 및 `sourceAction` 기준으로 {@link NotificationSettingRepository}에서 알림 설정을 조회합니다.
 * - 매칭된 설정의 `targetRoles`(쉼표 구분)를 파싱하여 각 역할에 맞는 알림을 생성합니다.
 * - `ROLE_MANUFACTURER` 역할인 경우 이벤트에 포함된 `companyName`으로 제조사 범위를 필터링하여 전달합니다.
 * [트랜잭션/보안/성능 정책]
 * - `@Async("auditExecutor")`를 통해 별도 백그라운드 스레드에서 실행되므로 호출부 트랜잭션 성능에 영향을 주지 않습니다.
 * - 역할별 알림 발송 실패 시 개별 try-catch로 격리하여 다른 역할의 알림 발송을 중단시키지 않습니다.
 * [연관 컴포넌트] {@link NotificationEvent}, {@link NotificationSettingRepository}, {@link NotificationService}
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationSettingRepository notificationSettingRepository;
    private final NotificationService notificationService;

    /**
     * 알림 이벤트를 비동기로 수신하여 매칭되는 알림 설정의 대상 역할들에게 알림을 발송합니다.
     *
     * @param event 발행된 QMS 공통 알림 이벤트
     */
    @Async("auditExecutor") // 비동기 백그라운드 스레드에서 실행하여 성능 지연 및 트랜잭션 충돌 방지
    @EventListener
    public void handleNotificationEvent(NotificationEvent event) {
        log.info(">>>> [NOTIFICATION EVENT DETECTED] Type: {}, Domain: {}, Action: {}, Title: {}", 
            event.getEventType(), event.getSourceDomain(), event.getSourceAction(), event.getTitle());

        java.util.List<com.example.ims.entity.NotificationSetting> matchedSettings = new java.util.ArrayList<>();

        // 1. eventType으로 직접 조회 시도
        if (event.getEventType() != null && !event.getEventType().trim().isEmpty()) {
            notificationSettingRepository.findByEventType(event.getEventType().trim())
                .ifPresent(matchedSettings::add);
        }

        // 2. eventType으로 지정하지 않았거나 찾지 못한 경우, sourceDomain 으로 조회하여 매칭하는 모든 것 필터링
        if (matchedSettings.isEmpty() && event.getSourceDomain() != null && !event.getSourceDomain().trim().isEmpty()) {
            String domain = event.getSourceDomain().trim();
            String action = event.getSourceAction() != null ? event.getSourceAction().trim() : "CREATE";
            
            java.util.List<com.example.ims.entity.NotificationSetting> domainSettings = notificationSettingRepository.findBySourceDomain(domain);
            for (com.example.ims.entity.NotificationSetting setting : domainSettings) {
                // 만약 DB의 sourceAction이 null이거나 비어있거나, 혹은 발행된 event의 action과 일치하면 매칭 성공
                if (setting.getSourceAction() == null || setting.getSourceAction().trim().isEmpty() || setting.getSourceAction().trim().equalsIgnoreCase(action)) {
                    matchedSettings.add(setting);
                }
            }
        }

        if (matchedSettings.isEmpty()) {
            log.warn("No NotificationSetting found for eventType: {} or sourceDomain: {}", event.getEventType(), event.getSourceDomain());
            return;
        }

        for (com.example.ims.entity.NotificationSetting setting : matchedSettings) {
            String targetRolesStr = setting.getTargetRoles();
            if (targetRolesStr != null && !targetRolesStr.trim().isEmpty()) {
                String[] roles = targetRolesStr.split(",");
                for (String role : roles) {
                    String cleanRole = role.trim();
                    if (cleanRole.isEmpty()) {
                        continue;
                    }
                    // 제조사 알림은 받을 회사마다 만든다. 받을 회사를 알 수 없으면 만들지 않는다.
                    List<String> companies = "ROLE_MANUFACTURER".equals(cleanRole)
                            ? manufacturerTargets(event) : Collections.singletonList(null);
                    for (String company : companies) {
                        try {
                            notificationService.createNotification(
                                event.getTitle(),
                                event.getMessage(),
                                event.getCategory() != null ? event.getCategory() : "GENERAL",
                                null,
                                cleanRole,
                                company,
                                event.getLinkUrl()
                            );
                            log.info(">>>> [NOTIFICATION EVENT SENT] Sent to role: {} via setting: {}", cleanRole, setting.getEventType());
                        } catch (Exception e) {
                            log.error("Failed to send event notification for role {} using setting {}: {}", cleanRole, setting.getEventType(), e.getMessage(), e);
                        }
                    }
                }
            }
        }
    }

    /** 제조사 알림을 받을 회사 목록. 전체 대상이면 회사 없음(null) 하나. */
    private static List<String> manufacturerTargets(NotificationEvent event) {
        if (event.isAllManufacturers()) {
            return Collections.singletonList(null);
        }
        List<String> names = event.getManufacturerNames() != null ? event.getManufacturerNames()
                : Collections.singletonList(event.getCompanyName());
        return names.stream().filter(name -> name != null && !name.isBlank()).distinct().toList();
    }
}
