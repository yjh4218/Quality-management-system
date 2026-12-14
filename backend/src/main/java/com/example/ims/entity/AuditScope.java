package com.example.ims.entity;

/**
 * [기능 정의] 내부심사 적용 범위(QMS 전체/공정/품질/설계/설비/협력업체) 열거형입니다.
 * [매핑 테이블명] Enum (`internal_audits.audit_scope`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] ISO 13485/22716 심사 계획 분류 코드
 */
public enum AuditScope {
    /** 전체 품질경영시스템 (QMS 전체) */
    QMS_FULL("전체 품질경영시스템 (QMS 전체)"),
    /** 제조 및 공정관리 */
    MANUFACTURING_PROCESS("제조 및 공정관리"),
    /** 품질관리 및 시험분석 */
    QUALITY_CONTROL("품질관리 및 시험분석"),
    /** 설계개발 및 DHF */
    DESIGN_DEVELOPMENT("설계개발 및 DHF"),
    /** 시설설비 및 청정환경 */
    FACILITY_EQUIPMENT("시설설비 및 청정환경"),
    /** 구매 및 협력업체 관리 */
    SUPPLIER_CHAIN("구매 및 협력업체 관리");

    private final String description;

    AuditScope(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
