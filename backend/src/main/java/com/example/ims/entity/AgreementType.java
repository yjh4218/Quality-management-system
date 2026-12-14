package com.example.ims.entity;

/**
 * [기능 정의] 협력사 품질협약서(QAA) 유형(ISO 13485:2016 §4.1.5 / ISO 22716 §12)을 정의하는 열거형입니다.
 * [매핑 테이블명] Enum (`quality_agreements.agreement_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 위탁제조·원자재·포장재·시험검사·멸균·물류 협약 분류
 */
public enum AgreementType {
    /** 위탁제조 및 충진포장 품질협약 (OEM/ODM) */
    CONTRACT_MANUFACTURING("위탁제조 및 충진포장 품질협약 (OEM/ODM)"),
    /** 핵심 원자재/성분 공급 품질보증협약 */
    RAW_MATERIAL("핵심 원자재/성분 공급 품질보증협약"),
    /** 직접 접촉 포장재 품질보증협약 */
    PACKAGING_MATERIAL("직접 접촉 포장재 품질보증협약"),
    /** 시험검사/성적서 발행 위탁협약 */
    QUALITY_CONTROL("시험검사/성적서 발행 위탁협약"),
    /** 멸균 유효성 공정 품질협약 */
    STERILIZATION("멸균 유효성 공정 품질협약"),
    /** 보관 및 GDP 물류품질협약 */
    STORAGE_DISTRIBUTION("보관 및 GDP 물류품질협약");

    private final String description;

    AgreementType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
