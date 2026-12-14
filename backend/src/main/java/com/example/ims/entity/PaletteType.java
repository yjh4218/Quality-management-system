package com.example.ims.entity;

import lombok.Getter;

/**
 * [기능 정의] 채널별 물류 팔레트 종류 열거형
 * [매핑 테이블명] Enum (물류/포장사양서 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
@Getter
public enum PaletteType {
    /** 아주팔레트 (1,100 x 1,100 mm) */
    AJU("아주팔레트 1,100 x 1,100 mm"),
    /** 나무 훈증 팔레트 (1,200 x 800 mm) */
    WOODEN_FUMIGATED("나무 팔레트 1,200 x 800 mm 훈증 팔레트"),
    /** 수출용 일회용 팔레트 */
    DISPOSABLE_EXPORT("수출용 일회용 팔레트");

    private final String description;

    PaletteType(String description) {
        this.description = description;
    }
}
