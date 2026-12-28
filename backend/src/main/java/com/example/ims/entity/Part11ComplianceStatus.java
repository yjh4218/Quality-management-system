package com.example.ims.entity;

/**
 * [기능 정의] 21 CFR Part 11 적합성 판정 상태 열거형
 * [매핑 테이블명] Enum (part11_assessment_items 상태 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum Part11ComplianceStatus {
    /** 완전 적합 */
    COMPLIANT("완전 적합 (Compliant)"),
    /** 부분 적합 / 보완 진행 중 */
    PARTIALLY_COMPLIANT("부분 적합 / 보완 진행 (Partially Compliant)"),
    /** 부적합 */
    NON_COMPLIANT("부적합 (Non-Compliant)"),
    /** 해당 없음 */
    NOT_APPLICABLE("해당 없음 (Not Applicable)"),
    NOT_ASSESSED("미평가 (Not Assessed)");

    private final String description;

    Part11ComplianceStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
