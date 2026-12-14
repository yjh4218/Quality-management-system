package com.example.ims.entity;

/**
 * [기능 정의] 부적합 보고서(NCR) 수명주기 상태(ISO 13485:2016 §8.3) 열거형입니다.
 * [매핑 테이블명] Enum (`non_conformance_reports.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 작성중 → 접수(격리) → 원인조사 → 처분심의 → 처분승인 → 재작업 → 유효성확인 → 종결
 */
public enum NcrStatus {
    /** 작성 중 */
    DRAFT("작성 중"),
    /** 접수 완료 (격리 보관) */
    SUBMITTED("접수 완료 (격리 보관)"),
    /** 원인 조사 중 (5-Why/어골도) */
    UNDER_INVESTIGATION("원인 조사 중 (5-Why/어골도)"),
    /** 처리방안 심의 대기 */
    DISPOSITION_PENDING("처리방안 심의 대기"),
    /** 처리방안 승인 완료 */
    DISPOSITION_APPROVED("처리방안 승인 완료"),
    /** 재작업/조치 실행 중 */
    REWORK_IN_PROGRESS("재작업/조치 실행 중"),
    /** 조치 유효성 확인 완료 */
    EFFECTIVENESS_VERIFIED("조치 유효성 확인 완료"),
    /** 최종 종결 (품질책임자 확인) */
    CLOSED("최종 종결 (품질책임자 확인)"),
    /** 무효/취소 */
    VOID("무효/취소");

    private final String description;

    NcrStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
