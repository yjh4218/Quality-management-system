package com.example.ims.entity;

/**
 * [기능 정의] 통제문서(DMS) 라이프사이클 상태(ISO 13485 §4.2.4 / ISO 22716 §17) 열거형입니다.
 * [매핑 테이블명] Enum (`controlled_documents.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 작성중 → 검토중 → 승인완료 → 배포/유효(EFFECTIVE) → 개정대체(SUPERSEDED)/폐기(OBSOLETE)
 */
public enum ControlledDocStatus {
    /** 작성중 */
    DRAFT("작성중", false),
    /** 검토중 */
    UNDER_REVIEW("검토중", false),
    /** 승인완료 */
    APPROVED("승인완료", false),
    /** 배포/유효 (현행 유효본) */
    EFFECTIVE("배포/유효", true),
    /** 개정대체 (신규 개정판 배포로 대체됨) */
    SUPERSEDED("개정대체", false),
    /** 폐기 */
    OBSOLETE("폐기", false);

    private final String description;
    private final boolean isCurrentEffective;

    ControlledDocStatus(String description, boolean isCurrentEffective) {
        this.description = description;
        this.isCurrentEffective = isCurrentEffective;
    }

    public String getDescription() {
        return description;
    }

    public boolean isCurrentEffective() {
        return isCurrentEffective;
    }
}
