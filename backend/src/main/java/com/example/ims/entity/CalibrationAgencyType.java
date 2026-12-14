package com.example.ims.entity;

/**
 * [기능 정의] 설비·계측기 교정 수행 기관 구분 열거형입니다.
 * [매핑 테이블명] Enum (`calibration_records.agency_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 사내 교정 / 국가공인 KOLAS / 제조사(OEM) 구분
 */
public enum CalibrationAgencyType {
    /** 사내 교정 */
    INTERNAL("사내 교정"),
    /** 국가공인 교정기관 (KOLAS) */
    EXTERNAL_KOLAS("국가공인 교정기관 (KOLAS)"),
    /** 장비 제조사 (OEM) */
    MANUFACTURER("장비 제조사 (OEM)");

    private final String description;

    CalibrationAgencyType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
