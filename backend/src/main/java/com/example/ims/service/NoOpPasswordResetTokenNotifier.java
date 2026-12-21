package com.example.ims.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * [기능 정의] 외부 메일 발송을 수행하지 않는 기본 안전 구현체(No-Op).
 * 토큰 원문이나 이메일 주소를 로그에 절대 기록하지 않습니다.
 */
@Component
@Slf4j
public class NoOpPasswordResetTokenNotifier implements PasswordResetTokenNotifier {

    @Override
    public void notifyResetToken(String email, String name, String rawToken) {
        log.info("[SECURITY] Password reset token issued (notifier not bound to external mail sender).");
    }
}
