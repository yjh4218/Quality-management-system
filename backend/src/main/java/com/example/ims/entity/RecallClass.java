package com.example.ims.entity;

/**
 * [기능 정의] 제품 회수 위해도 등급 열거형
 * [매핑 테이블명] Enum (product_recalls 회수 등급 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum RecallClass {
    /** 1등급 (사망/중대한 건강피해 위험) */
    CLASS_1("1등급 (사망/중대한 건강피해 위험)"),
    /** 2등급 (일시적/가역적 건강피해 위험) */
    CLASS_2("2등급 (일시적/가역적 건강피해 위험)"),
    /** 3등급 (경미한 위반/건강피해 희박) */
    CLASS_3("3등급 (경미한 위반/건강피해 희박)");

    private final String description;

    RecallClass(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
