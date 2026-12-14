package com.example.ims.entity;

/**
 * [기능 정의] 교육훈련 구분 카테고리 열거형
 * [매핑 테이블명] Enum (training_courses 교육 분류 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum (ISO 13485 §6.2 / ISO 22716 §3 기준)
 */
public enum TrainingCategory {
    /** 화장품 우수제조관리기준 (GMP) */
    GMP("화장품 우수제조관리기준 (GMP)"),
    /** 의료기기 품질경영/규제 (ISO 13485) */
    MEDICAL_DEVICE("의료기기 품질경영/규제 (ISO 13485)"),
    /** 정보보안 및 전자기록 (21 CFR Part 11) */
    SECURITY("정보보안 및 전자기록 (21 CFR Part 11)"),
    /** 산업안전 및 보건위생 */
    SAFETY("산업안전 및 보건위생"),
    /** 품질경영 일반 (CAPA/위험관리/내부심사) */
    QUALITY_GENERAL("품질경영 일반 (CAPA/위험관리/내부심사)");

    private final String description;

    TrainingCategory(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
