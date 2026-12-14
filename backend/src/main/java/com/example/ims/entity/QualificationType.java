package com.example.ims.entity;

/**
 * [기능 정의] 직무 자격 구분 열거형
 * [매핑 테이블명] Enum (user_qualifications.qualification_type 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum QualificationType {
    /** 법정 필수 자격 (제조/책임판매관리자 등) */
    LEGAL_MANDATORY("법정 필수 자격 (제조/책임판매관리자 등)"),
    /** 사내 전문 자격 (출하판정원/분석원 등) */
    INTERNAL_CERTIFIED("사내 전문 자격 (출하판정원/분석원 등)"),
    /** 심사원 자격 (내부심사/공급업체 실사원) */
    AUDITOR("심사원 자격 (내부심사/공급업체 실사원)"),
    /** 특수공정 작업원 (무균/멸균/조제/세척) */
    OPERATOR("특수공정 작업원 (무균/멸균/조제/세척)");

    private final String description;

    QualificationType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
