package com.example.ims.entity;

/**
 * [기능 정의] 직무 자격 유효 상태 열거형
 * [매핑 테이블명] Enum (user_qualifications.status 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum QualificationStatus {
    /** 적격 (자격 유효) */
    QUALIFIED("적격 (자격 유효)"),
    /** 조건부 적격 (수습/수퍼비전 대상) */
    CONDITIONAL("조건부 적격 (수습/수퍼비전 대상)"),
    /** 기한 만료 (재인증 필요) */
    EXPIRED("기한 만료 (재인증 필요)"),
    /** 자격 정지 */
    SUSPENDED("자격 정지");

    private final String description;

    QualificationStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
