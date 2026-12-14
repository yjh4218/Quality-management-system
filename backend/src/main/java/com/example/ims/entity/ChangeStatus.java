package com.example.ims.entity;

/**
 * [기능 정의] 변경관리 8단계 라이프사이클 상태 열거형입니다.
 * [매핑 테이블명] Enum (`change_requests.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 작성중 → 제출 → 영향평가 → CCB심의 → 승인 → 실행 → 효과성평가 → 종결/반려/취소
 */
public enum ChangeStatus {
    /** 작성 중 */
    DRAFT("작성 중"),
    /** 제출됨 */
    SUBMITTED("제출됨"),
    /** 영향평가 중 */
    IMPACT_ASSESSING("영향평가 중"),
    /** CCB 심의 중 */
    CCB_REVIEW("CCB 심의 중"),
    /** 승인됨 */
    APPROVED("승인됨"),
    /** 실행 중 */
    IN_PROGRESS("실행 중"),
    /** 효과성 평가 중 */
    EFFECTIVENESS_CHECK("효과성 평가 중"),
    /** 최종 종결 */
    CLOSED("최종 종결"),
    /** 반려/부결 */
    REJECTED("반려/부결"),
    /** 취소됨 */
    CANCELLED("취소됨");

    private final String description;

    ChangeStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
