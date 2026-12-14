package com.example.ims.entity;

/**
 * [기능 정의] 시정·예방조치 효과성 검증 판정 열거형
 * [매핑 테이블명] Enum (CAPA/NCR 검증 판정 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum VerificationResult {
    /** 검증 대기 */
    PENDING("검증 대기"),
    /** 검증 적합 */
    PASS("검증 적합"),
    /** 검증 불합격 */
    FAIL("검증 불합격");

    private final String description;

    VerificationResult(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
