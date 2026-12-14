package com.example.ims.entity;

/**
 * [기능 정의] 설비 및 계측기 분류 카테고리 열거형입니다.
 * [매핑 테이블명] Enum (`equipments.category`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 계측기·제조설비·유틸리티·보관설비·기타 구분
 */
public enum EquipmentCategory {
    /** 계측기/시험장비 */
    MEASURING_INSTRUMENT("계측기/시험장비"),
    /** 제조설비/가공기 */
    PRODUCTION_EQUIPMENT("제조설비/가공기"),
    /** 유틸리티/공조/순수 */
    UTILITY_FACILITY("유틸리티/공조/순수"),
    /** 보관/냉장설비 */
    STORAGE_EQUIPMENT("보관/냉장설비"),
    /** 기타 설비 */
    OTHER("기타 설비");

    private final String description;

    EquipmentCategory(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
