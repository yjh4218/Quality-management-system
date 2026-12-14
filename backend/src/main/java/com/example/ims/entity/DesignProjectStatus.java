package com.example.ims.entity;

/**
 * [기능 정의] 설계개발 프로젝트 진행 상태 열거형입니다.
 * [매핑 테이블명] Enum (`design_projects.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 진행중 / 단계심의중 / 단계승인 / 일시보류 / 개발완료 / 취소 구분
 */
public enum DesignProjectStatus {
    /** 진행중 */
    ACTIVE("진행중"),
    /** 단계 심의중 */
    UNDER_REVIEW("단계 심의중"),
    /** 단계 승인 */
    APPROVED("단계 승인"),
    /** 일시 보류 */
    ON_HOLD("일시 보류"),
    /** 개발 완료 */
    COMPLETED("개발 완료"),
    /** 프로젝트 취소 */
    CANCELLED("프로젝트 취소");

    private final String description;

    DesignProjectStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
