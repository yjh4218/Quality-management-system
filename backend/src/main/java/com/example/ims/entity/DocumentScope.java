package com.example.ims.entity;

/**
 * [기능 정의] 협력사 필수서류 적용 대상 범위(품목 단위/제조사 단위) 열거형입니다.
 * [매핑 테이블명] Enum (`custom_document_types.scope`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] `PRODUCT`(마스터 품목 단위)와 `MANUFACTURER`(제조사 단위) 구분
 */
public enum DocumentScope {
    /** 품목 단위 (isMaster = true인 마스터 품목만) */
    PRODUCT,
    /** 제조사 단위 */
    MANUFACTURER
}
