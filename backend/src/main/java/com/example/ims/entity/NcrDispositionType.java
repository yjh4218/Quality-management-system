package com.example.ims.entity;

/**
 * [기능 정의] 부적합품 처리(Disposition) 방안(ISO 13485:2016 §8.3 / 21 CFR 820.90) 열거형입니다.
 * [매핑 테이블명] Enum (`non_conformance_reports.disposition_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 미결/폐기/공급사반품/재작업/특채승인/등급하향/재시험출하 구분
 */
public enum NcrDispositionType {
    /** 처리방안 미결/검토 중 */
    PENDING("처리방안 미결/검토 중"),
    /** 폐기 처분 (전량 소각/폐수 처리) */
    SCRAP("폐기 처분 (전량 소각/폐수 처리)"),
    /** 공급사 반품 (클레임 및 환불/교환) */
    RETURN_TO_SUPPLIER("공급사 반품 (클레임 및 환불/교환)"),
    /** 재작업 (승인된 SOP 지침 및 재검사 필수) */
    REWORK("재작업 (승인된 SOP 지침 및 재검사 필수)"),
    /** 특채/양보 승인 (기준 이탈이나 안전성/유효성 입증 조건부 허용) */
    CONCESSION("특채/양보 승인 (기준 이탈이나 안전성/유효성 입증 조건부 허용)"),
    /** 등급 하향 / 타 용도 전용 */
    DOWNGRADE("등급 하향 / 타 용도 전용"),
    /** 추가/재시험 후 조건부 출하 허용 */
    RETEST_RELEASE("추가/재시험 후 조건부 출하 허용");

    private final String description;

    NcrDispositionType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
