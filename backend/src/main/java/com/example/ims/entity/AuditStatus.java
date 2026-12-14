package com.example.ims.entity;

/**
 * [기능 정의] 내부심사 진행 상태 라이프사이클 열거형입니다.
 * [매핑 테이블명] Enum (`internal_audits.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 계획 수립 → 진행 중 → 보고서 작성 → 승인 → 후속조치 → 종결/취소
 */
public enum AuditStatus {
    /** 계획 수립 */
    PLANNED("계획 수립"),
    /** 심사 진행 중 */
    IN_PROGRESS("심사 진행 중"),
    /** 보고서 작성 중 */
    REPORT_PENDING("보고서 작성 중"),
    /** 심사 보고 승인 */
    APPROVED("심사 보고 승인"),
    /** 후속 조치 추적 */
    FOLLOW_UP("후속 조치 추적"),
    /** 최종 종결 */
    CLOSED("최종 종결"),
    /** 심사 취소 */
    CANCELLED("심사 취소");

    private final String description;

    AuditStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
