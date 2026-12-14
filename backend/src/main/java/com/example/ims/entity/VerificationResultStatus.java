package com.example.ims.entity;

/**
 * [기능 정의] 밸리데이션/점검 항목 검증 결과 상태 열거형
 * [매핑 테이블명] Enum (검증 결과 상태 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum VerificationResultStatus {
    /** 검증 대기 */
    PENDING("검증 대기"),
    /** 적합 (PASS) */
    PASS("적합 (PASS)"),
    /** 부적합 (FAIL) */
    FAIL("부적합 (FAIL)"),
    /** 해당 없음 (N/A) */
    NOT_APPLICABLE("해당 없음 (N/A)");

    private final String description;

    VerificationResultStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
