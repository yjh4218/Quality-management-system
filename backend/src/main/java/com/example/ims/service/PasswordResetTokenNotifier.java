package com.example.ims.service;

/**
 * [기능 정의] 비밀번호 재설정 일회용 토큰 전달을 위한 알림 인터페이스.
 * 외부 메일 발송 로직과 도메인 토큰 발급 로직을 분리하며, 테스트에서는 테스트 더블을 주입합니다.
 */
public interface PasswordResetTokenNotifier {
    /**
     * 발급된 일회용 재설정 토큰을 사용자에게 전달합니다.
     *
     * @param email    수신자 이메일
     * @param name     수신자 이름
     * @param rawToken 일회용 원본 토큰 (DB 에는 SHA-256 해시만 저장)
     */
    void notifyResetToken(String email, String name, String rawToken);
}
