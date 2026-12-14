package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CAPA 발생 영역 카테고리 열거형입니다.
 * [매핑 테이블명] Enum (`capa_records.category`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 완제품·포장재·공정·설비·원료·규제·문서·환경 분류
 */
@Getter
@RequiredArgsConstructor
public enum CapaCategory {
    /** 완제품 품질 */
    PRODUCT_QUALITY("완제품 품질"),
    /** 용기 / 포장재 / 표시기재 */
    PACKAGING("용기 / 포장재 / 표시기재"),
    /** 제조 공정 제어 */
    PROCESS_CONTROL("제조 공정 제어"),
    /** 설비 / 장비 / 교정 */
    EQUIPMENT_FACILITY("설비 / 장비 / 교정"),
    /** 원료 / 부자재 */
    RAW_MATERIAL("원료 / 부자재"),
    /** 규제 / 표준 / 인허가 */
    COMPLIANCE("규제 / 표준 / 인허가"),
    /** 품질 문서 / 기록 관리 */
    DOCUMENTATION("품질 문서 / 기록 관리"),
    /** 환경 모니터링 / 클린룸 */
    ENVIRONMENT_CLEANROOM("환경 모니터링 / 클린룸");

    private final String description;
}
