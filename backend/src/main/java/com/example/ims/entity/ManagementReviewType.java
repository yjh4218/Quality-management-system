package com.example.ims.entity;

/**
 * [기능 정의] 경영검토 실시 주기/유형 열거형입니다.
 * [매핑 테이블명] Enum (`management_reviews.review_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 정기 연차 / 반기 / 특별 경영검토 구분
 */
public enum ManagementReviewType {
    /** 정기 연차 경영검토 */
    REGULAR_ANNUAL("정기 연차 경영검토"),
    /** 반기 경영검토 */
    SEMI_ANNUAL("반기 경영검토"),
    /** 특별 경영검토 (중대 이슈/규제 변경) */
    SPECIAL_REVIEW("특별 경영검토 (중대 이슈/규제 변경)");

    private final String description;

    ManagementReviewType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
