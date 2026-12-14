package com.example.ims.entity;

/**
 * [기능 정의] 경영검토 출력 결정사항 3대 분류 열거형입니다.
 * [매핑 테이블명] Enum (경영검토 출력 항목 분류용)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] QMS 개선 / 제품 개선 / 자원 배분 구분
 */
public enum ManagementReviewOutputCategory {
    /** QMS 및 프로세스 효과성 개선 조치 */
    QMS_IMPROVEMENT("QMS 및 프로세스 효과성 개선 조치"),
    /** 고객/규제 요구사항 관련 제품 개선 */
    PRODUCT_IMPROVEMENT("고객/규제 요구사항 관련 제품 개선"),
    /** 필요 자원(인력/설비/예산) 배분 및 지원 결정 */
    RESOURCE_ALLOCATION("필요 자원(인력/설비/예산) 배분 및 지원 결정");

    private final String description;

    ManagementReviewOutputCategory(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
