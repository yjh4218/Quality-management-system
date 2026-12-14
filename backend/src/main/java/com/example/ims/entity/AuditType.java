package com.example.ims.entity;

/**
 * [기능 정의] 내부심사 및 자체점검 유형 열거형입니다.
 * [매핑 테이블명] Enum (`internal_audits.audit_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] ISO 13485 정기/특별 심사, ISO 22716/CGMP 자체점검, 사전모의심사 구분
 */
public enum AuditType {
    /** 정기 내부심사 (ISO 13485) */
    REGULAR_INTERNAL("정기 내부심사 (ISO 13485)"),
    /** 특별/수시 내부심사 */
    SPECIAL_INTERNAL("특별/수시 내부심사"),
    /** 화장품 자체점검 (ISO 22716/CGMP) */
    SELF_INSPECTION_CGMP("화장품 자체점검 (ISO 22716/CGMP)"),
    /** 인증/규제기관 사전모의심사 */
    PRE_INSPECTION("인증/규제기관 사전모의심사");

    private final String description;

    AuditType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
