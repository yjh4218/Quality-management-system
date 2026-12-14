package com.example.ims.entity;

/**
 * [기능 정의] 설계개발 Stage-Gate 심의 판정 결과 열거형입니다.
 * [매핑 테이블명] Enum (`design_review_records.gate_decision`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 승인(GO) / 조건부승인(CONDITIONAL_GO) / 보류(HOLD) / 반려(REJECT) 구분
 */
public enum GateDecision {
    /** 다음 단계 승인 (GO) */
    GO("다음 단계 승인 (GO)"),
    /** 조건부 승인 (Conditional GO) */
    CONDITIONAL_GO("조건부 승인 (Conditional GO)"),
    /** 보류 (HOLD) */
    HOLD("보류 (HOLD)"),
    /** 반려/재작업 (REJECT) */
    REJECT("반려/재작업 (REJECT)");

    private final String description;

    GateDecision(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
