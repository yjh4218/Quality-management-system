package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CAPA 발의 출처(발생 소스) 구분 열거형입니다.
 * [매핑 테이블명] Enum (`capa_records.source_type`)
 * [주요 연관관계(FK)] 없음 (`source_id`, `source_number`와 함께 출처 추적)
 * [감사/동시성 정책] 불만·NCR·공급업체심사·변경관리·내부감사·검사일탈·규제지적·자체발굴 구분
 */
@Getter
@RequiredArgsConstructor
public enum CapaSourceType {
    /** 고객 불만 / 이상사례 */
    COMPLAINT_SAFETY("고객 불만 / 이상사례"),
    /** 부적합품 (NCR) */
    NCR("부적합품 (NCR)"),
    /** 공급업체 / 제조사 심사 */
    SUPPLIER_AUDIT("공급업체 / 제조사 심사"),
    /** 변경관리 (Change Control) */
    CHANGE_CONTROL("변경관리 (Change Control)"),
    /** 내부감사 / 자체점검 */
    INTERNAL_AUDIT("내부감사 / 자체점검"),
    /** 품질 검사 일탈 */
    INSPECTION_DEFECT("품질 검사 일탈"),
    /** 규제기관 지적사항 */
    REGULATORY_FINDING("규제기관 지적사항"),
    /** 자체 발굴 / 상시 개선 */
    AD_HOC("자체 발굴 / 상시 개선");

    private final String description;
}
