package com.example.ims.entity;

/**
 * [기능 정의] 대만 C값 분기용 포장 재질 유형(단일재질/복합재질) 열거형입니다.
 * [매핑 테이블명] Enum (포장공간비율 재질 판정용)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 단일재질(`SINGLE_MATERIAL`) / 복합재질(`COMPOSITE_MATERIAL`) 구분
 */
public enum PackagingMaterialType {
    /** 단일재질 */
    SINGLE_MATERIAL,
    /** 복합재질 (2종 이상 혼합) */
    COMPOSITE_MATERIAL
}
