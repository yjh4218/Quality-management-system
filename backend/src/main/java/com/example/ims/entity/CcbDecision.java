package com.example.ims.entity;

/**
 * [기능 정의] 변경관리위원회(CCB: Change Control Board) 심의 결정 열거형입니다.
 * [매핑 테이블명] Enum (`change_requests.ccb_decision`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 승인 / 조건부 승인 / 부결·반려 / 보완 요구 구분
 */
public enum CcbDecision {
    /** 승인 (Approved) */
    APPROVED("승인 (Approved)"),
    /** 조건부 승인 (Conditionally Approved) */
    CONDITIONALLY_APPROVED("조건부 승인 (Conditionally Approved)"),
    /** 부결/반려 (Rejected) */
    REJECTED("부결/반려 (Rejected)"),
    /** 보완 요구 (More Info Required) */
    MORE_INFO_REQUIRED("보완 요구 (More Info Required)");

    private final String description;

    CcbDecision(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
