package com.example.ims.entity;

/**
 * [기능 정의] 공급업체 유형 분류 열거형
 * [매핑 테이블명] Enum (supplier_qualifications.supplier_type 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum (ISO 13485 §7.4 / ISO 22716 §12)
 */
public enum SupplierType {
    /** 원자재/원료의약품/성분 공급사 */
    RAW_MATERIAL("원자재/원료의약품/성분 공급사"),
    /** 용기/라벨/1·2차 포장재 공급사 */
    PACKAGING("용기/라벨/1·2차 포장재 공급사"),
    /** 위탁제조/충진포장 OEM/ODM */
    CONTRACT_MANUFACTURER("위탁제조/충진포장 OEM/ODM"),
    /** 공인 시험/검사 위탁기관 */
    TESTING_LAB("공인 시험/검사 위탁기관"),
    /** 멸균/방사선조사 위탁업체 */
    STERILIZATION("멸균/방사선조사 위탁업체"),
    /** 보관/물류/유통 서비스사 */
    SERVICE_LOGISTICS("보관/물류/유통 서비스사");

    private final String description;

    SupplierType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
