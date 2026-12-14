package com.example.ims.entity;

/**
 * [기능 정의] 공급업체 정기 평가 등급(A/B/C/D) 열거형
 * [매핑 테이블명] Enum (supplier_qualifications / supplier_evaluations 등급 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum (총점 기반 등급 산출 메서드 포함)
 */
public enum SupplierGrade {
    /** A등급 (우수 - 90점 이상) */
    GRADE_A("A등급 (우수 - 90점 이상)"),
    /** B등급 (양호 - 80~89점) */
    GRADE_B("B등급 (양호 - 80~89점)"),
    /** C등급 (주의/조건부 - 70~79점) */
    GRADE_C("C등급 (주의/조건부 - 70~79점)"),
    /** D등급 (부적격 - 70점 미만) */
    GRADE_D("D등급 (부적격 - 70점 미만)");

    private final String description;

    SupplierGrade(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public static SupplierGrade calculateGrade(int totalScore) {
        if (totalScore >= 90) return GRADE_A;
        if (totalScore >= 80) return GRADE_B;
        if (totalScore >= 70) return GRADE_C;
        return GRADE_D;
    }
}
