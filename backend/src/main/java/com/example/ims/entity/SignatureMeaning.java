package com.example.ims.entity;

/**
 * [기능 정의] 21 CFR Part 11 전자서명 의미(Signing Meaning) 열거형
 * [매핑 테이블명] Enum (electronic_signatures 서명 의미 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum SignatureMeaning {
    /** 작성 완료 (Author/Created) */
    AUTHOR("작성 완료 (Author/Created)"),
    /** 기술 및 절차 검토 완료 (Reviewed) */
    REVIEWER("기술 및 절차 검토 완료 (Reviewed)"),
    /** 부서장 승인 (Approved) */
    APPROVER("부서장 승인 (Approved)"),
    /** 품질책임자 최종 인가 (Quality Authority Release) */
    QUALITY_AUTHORITY("품질책임자 최종 인가 (Quality Authority Release)"),
    /** 입회 및 시험 확인 (Witness/Verified) */
    WITNESS("입회 및 시험 확인 (Witness/Verified)");

    private final String description;

    SignatureMeaning(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
