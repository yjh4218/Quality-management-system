package com.example.ims.entity;

/**
 * [기능 정의] 포장공간비율 계산용 제품 내용물 제형 구분 열거형입니다.
 * [매핑 테이블명] Enum (`products.content_type` 등)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 액상/크림/분말/왁스/치약/마스크시트/기타 제형별 중국 GB 23350 k계수 분기 기준
 */
public enum ContentType {
    /** 액상형 */
    LIQUID,
    /** 크림/에멀전형 */
    CREAM_EMULSION,
    /** 분말형 */
    POWDER,
    /** 왁스형 */
    WAX,
    /** 치약형 */
    TOOTHPASTE,
    /** 마스크팩 시트형 */
    MASK_SHEET,
    /** 기타 */
    ETC
}
