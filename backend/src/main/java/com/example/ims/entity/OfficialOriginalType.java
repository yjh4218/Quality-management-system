package com.example.ims.entity;

/**
 * [기능 정의] 21 CFR Part 11 공식 기록(Official Record) 원본 보관 형태 열거형입니다.
 * [매핑 테이블명] Enum (`official_record_policies.official_original_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 완전 전자기록(ELECTRONIC_ONLY) / 하이브리드(HYBRID, DEC-01) / 종이 원본(PAPER_ONLY) 구분
 */
public enum OfficialOriginalType {
    /** 완전 전자기록 (Electronic Original - 21 CFR Part 11) */
    ELECTRONIC_ONLY("완전 전자기록 (Electronic Original - 21 CFR Part 11)"),
    /** 하이브리드 (화면 전자서명 + 인쇄본 서명부 보관 - DEC-01) */
    HYBRID("하이브리드 (화면 전자서명 + 인쇄본 서명부 보관 - DEC-01)"),
    /** 수기/종이 원본 보관 (시스템은 보조 열람) */
    PAPER_ONLY("수기/종이 원본 보관 (시스템은 보조 열람)");

    private final String description;

    OfficialOriginalType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
