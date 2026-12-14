package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] 제품 규제 유형 분류(화장품/의료기기/일반) 열거형
 * [매핑 테이블명] Enum (클레임·이상사례·규제 판정 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum (ISO 13485 / ISO 22716 기준)
 */
@Getter
@RequiredArgsConstructor
public enum ProductRegulatoryType {
    /** 화장품 (ISO 22716 / 화장품 안전성 정보 보고 관리 규정) */
    COSMETIC("화장품", "ISO 22716 / 화장품 안전성 정보 보고 관리 규정"),
    /** 의료기기 (ISO 13485 / 21 CFR 820.198 고객 불만 및 MDR 관리 규정) */
    MEDICAL_DEVICE("의료기기", "ISO 13485 / 21 CFR 820.198 고객 불만 및 MDR 관리 규정"),
    /** 일반 공산품 (일반 품질 관리 규정) */
    GENERAL("일반 공산품", "일반 품질 관리 규정");

    private final String description;
    private final String standardGuide;
}
