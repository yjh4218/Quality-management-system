package com.example.ims.entity;

/**
 * [기능 정의] 부적합(NCR) 및 불만 후속 조치 과제 진행 상태 열거형입니다.
 * [매핑 테이블명] Enum (`ncr_action_items.status`, `complaint_action_items.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 대기(PENDING) → 진행중(IN_PROGRESS) → 완료(COMPLETED) / 취소(CANCELLED)
 */
public enum NcrActionStatus {
    /** 대기 */
    PENDING("대기"),
    /** 진행 중 */
    IN_PROGRESS("진행 중"),
    /** 완료 */
    COMPLETED("완료"),
    /** 취소 */
    CANCELLED("취소");

    private final String description;

    NcrActionStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
