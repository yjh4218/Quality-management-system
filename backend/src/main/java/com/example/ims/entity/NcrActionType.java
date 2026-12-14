package com.example.ims.entity;

/**
 * [기능 정의] 부적합(NCR) 조치 과제 유형 열거형입니다.
 * [매핑 테이블명] Enum (`ncr_action_items.action_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 초동 시정조치 / 재발방지 / 재작업 / 전수재검사 구분
 */
public enum NcrActionType {
    /** 초동 시정조치 (격리, 반품, 폐기 등 즉각 조치) */
    CORRECTION("초동 시정조치 (격리, 반품, 폐기 등 즉각 조치)"),
    /** 재발 방지 대책 */
    PREVENTIVE("재발 방지 대책"),
    /** 재작업 수행 */
    REWORK("재작업 수행"),
    /** 전수 재검사 및 유효성 확인 */
    RE_INSPECTION("전수 재검사 및 유효성 확인");

    private final String description;

    NcrActionType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
