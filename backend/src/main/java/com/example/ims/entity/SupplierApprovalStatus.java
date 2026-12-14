package com.example.ims.entity;

/**
 * [기능 정의] 공급업체 품질 적격성 승인 상태(ASL) 열거형
 * [매핑 테이블명] Enum (supplier_qualifications.approval_status 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum SupplierApprovalStatus {
    /** 적격성 심사대기 */
    PENDING_QUALIFICATION("적격성 심사대기"),
    /** 공식 승인 (거래가능) */
    APPROVED("공식 승인 (거래가능)"),
    /** 조건부 승인 (모니터링 대상) */
    CONDITIONALLY_APPROVED("조건부 승인 (모니터링 대상)"),
    /** 자격 미달 (거래 불가) */
    DISQUALIFIED("자격 미달 (거래 불가)"),
    /** 잠정 거래 정지 (CAPA 진행중) */
    SUSPENDED("잠정 거래 정지 (CAPA 진행중)");

    private final String description;

    SupplierApprovalStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
