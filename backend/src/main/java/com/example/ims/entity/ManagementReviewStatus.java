package com.example.ims.entity;

/**
 * [기능 정의] 경영검토 진행 상태 열거형입니다.
 * [매핑 테이블명] Enum (`management_reviews.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 일정수립 → 회의진행 → 회의록초안 → 최고경영자승인 전이
 */
public enum ManagementReviewStatus {
    /** 일정 수립/소집 통보 */
    SCHEDULED("일정 수립/소집 통보"),
    /** 회의 진행 중 */
    IN_SESSION("회의 진행 중"),
    /** 회의록 초안 작성 */
    MINUTES_DRAFTED("회의록 초안 작성"),
    /** 최고경영자 승인 및 종결 */
    APPROVED("최고경영자 승인 및 종결");

    private final String description;

    ManagementReviewStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
