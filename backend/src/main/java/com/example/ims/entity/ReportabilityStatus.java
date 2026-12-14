package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] 규제기관(식약처/FDA MDR) 보고 대상 판정 상태 열거형
 * [매핑 테이블명] Enum (이상사례/안전성 보고 판정 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum (화장품법 제5조의2 / 21 CFR 803 MDR 기준)
 */
@Getter
@RequiredArgsConstructor
public enum ReportabilityStatus {
    /** 보고 비대상 */
    NOT_REPORTABLE("보고 비대상", "경미한 이상사례 또는 제품 무관으로 법정 보고 기준에 해당하지 않음"),
    /** 보고 대상 (기한 내 보고 필요) */
    REPORTABLE("보고 대상 (기한 내 보고 필요)", "중대한 유해사례 또는 MDR 기준으로 관할 규제당국에 법정 기한 내 보고해야 함"),
    /** 규제기관 보고 완료 */
    REPORTED("규제기관 보고 완료", "식약처 또는 FDA에 정식 보고서 제출 및 접수 완료됨"),
    /** 법적 보고 면제 */
    EXEMPT("법적 보고 면제", "전문가 위원회 심의 결과 법적 보고 의무가 면제됨");

    private final String label;
    private final String description;
}
