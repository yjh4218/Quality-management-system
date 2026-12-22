package com.example.ims.scheduler;

import com.example.ims.service.AuditLogService;
import com.example.ims.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 감사 로그 HMAC 체인을 매일 검증하고, 깨졌으면 관리자에게 알린다. {@code app.audit.verify-cron=-} 이면 끈다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditChainVerifyScheduler {

    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    @Scheduled(cron = "${app.audit.verify-cron:0 30 4 * * *}", zone = "Asia/Seoul")
    public void verifyAuditChain() {
        try {
            Map<String, Object> result = auditLogService.verifyChain();
            if (Boolean.TRUE.equals(result.get("valid"))) {
                log.info("[AUDIT VERIFY] valid, checked={}, legacySkipped={}",
                        result.get("totalChecked"), result.get("legacySkipped"));
                return;
            }
            log.error("[AUDIT VERIFY] chain broken at id={}, reason={}", result.get("brokenAtId"), result.get("reason"));
            alert("감사 로그 ID " + result.get("brokenAtId") + " 에서 체인이 맞지 않습니다. (" + result.get("reason") + ")");
        } catch (Exception e) {
            log.error("[AUDIT VERIFY] verification failed to run: {}", e.getClass().getSimpleName(), e);
            alert("감사 로그 정기 검증을 실행하지 못했습니다. 서버 로그를 확인해 주세요.");
        }
    }

    private void alert(String message) {
        notificationService.createNotification("감사 로그 무결성 경고", message, "SYSTEM",
                null, "ROLE_ADMIN", null, null);
    }
}
