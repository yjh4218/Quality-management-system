package com.example.ims.entity;

/**
 * [기능 정의] 21 CFR Part 11 전자서명 재인증 수단 열거형
 * [매핑 테이블명] Enum (electronic_signatures 재인증 수단 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum SignatureReauthMethod {
    /** 비밀번호 2차 재인증 */
    PASSWORD("비밀번호 2차 재인증 (Password Re-auth)"),
    /** 2단계 보안 OTP 인증 */
    TWO_FACTOR("2단계 보안 OTP 인증 (2FA OTP)"),
    /** 생체/보안키 인증 (FIDO2/Biometrics) */
    BIOMETRIC("생체/보안키 인증 (FIDO2/Biometrics)");

    private final String description;

    SignatureReauthMethod(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
