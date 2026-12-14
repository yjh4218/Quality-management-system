package com.example.ims.entity;

/**
 * [기능 정의] 일본 세트박스 유리 용기 예외 판정용 재질 유형 열거형입니다.
 * [매핑 테이블명] Enum (포장공간비율 재질 판정용)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 유리(`GLASS`) / 기타 일반 재질(`OTHER`) 구분
 */
public enum MaterialType {
    /** 유리 */
    GLASS,
    /** 기타 일반 재질 */
    OTHER
}
