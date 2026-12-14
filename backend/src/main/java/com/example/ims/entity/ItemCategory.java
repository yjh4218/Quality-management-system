package com.example.ims.entity;

import lombok.Getter;

/**
 * [기능 정의] 품목의 법적 규제 분류(화장품 / 의료기기) 열거형입니다.
 * [매핑 테이블명] Enum (품목 규제 구분용)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] ISO 22716(화장품) / ISO 13485·21 CFR 820(의료기기) 적용 기준 분기
 */
@Getter
public enum ItemCategory {
    /** 화장품 (ISO 22716 / 화장품법 관리 품목) */
    COSMETICS("화장품", "ISO 22716 / 화장품법 관리 품목"),
    /** 의료기기 (ISO 13485 / 21 CFR 820 관리 품목) */
    MEDICAL_DEVICE("의료기기", "ISO 13485 / 21 CFR 820 관리 품목");

    private final String description;
    private final String detail;

    ItemCategory(String description, String detail) {
        this.description = description;
        this.detail = detail;
    }
}
