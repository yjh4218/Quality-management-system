package com.example.ims.entity;

/**
 * [기능 정의] 변경관리 요청의 긴급도 등급 열거형입니다.
 * [매핑 테이블명] Enum (`change_requests.urgency`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 긴급 / 일반 / 경미 변경 절차 구분
 */
public enum ChangeUrgency {
    /** 긴급 (안전/법적 긴급조치) */
    EMERGENCY("긴급 (안전/법적 긴급조치)"),
    /** 일반 (정규 절차) */
    STANDARD("일반 (정규 절차)"),
    /** 경미 (단순 오탈자/경미 변경) */
    MINOR("경미 (단순 오탈자/경미 변경)");

    private final String description;

    ChangeUrgency(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
