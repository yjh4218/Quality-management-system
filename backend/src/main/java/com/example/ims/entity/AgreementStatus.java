package com.example.ims.entity;

/**
 * [기능 정의] 협력사 품질협약서(QAA)의 효력 상태를 정의하는 열거형입니다.
 * [매핑 테이블명] Enum (`quality_agreements.agreement_status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 유효/만료임박(30일 이내)/만료/해지 상태 전이 기준
 */
public enum AgreementStatus {
    /** 정상 효력 발효 중 */
    ACTIVE("유효 (정상 효력 발효중)"),
    /** 만료일 30일 이내 갱신 필요 */
    EXPIRING_SOON("만료 임박 (30일 이내 갱신 필요)"),
    /** 협약 기간 만료 (재체결 필요) */
    EXPIRED("기간 만료 (재체결 필요)"),
    /** 거래 종료에 따른 협약 해지 */
    TERMINATED("협약 해지 (거래 종료)");

    private final String description;

    AgreementStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
