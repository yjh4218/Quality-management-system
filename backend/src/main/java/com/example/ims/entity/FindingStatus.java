package com.example.ims.entity;

/**
 * [기능 정의] 내부심사 지적사항 시정조치 진행 상태 열거형입니다.
 * [매핑 테이블명] Enum (`audit_findings.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 요구/대기(OPEN) → 대책제출 → CAPA연계 → 검증완료 → 종결 전이
 */
public enum FindingStatus {
    /** 시정조치 요구/대기 */
    OPEN("시정조치 요구/대기"),
    /** 대책서 제출 완료 */
    ACTION_SUBMITTED("대책서 제출 완료"),
    /** CAPA 발행 연계 */
    CAPA_LINKED("CAPA 발행 연계"),
    /** 시정조치 검증 완료 */
    VERIFIED("시정조치 검증 완료"),
    /** 최종 종결 */
    CLOSED("최종 종결");

    private final String description;

    FindingStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
