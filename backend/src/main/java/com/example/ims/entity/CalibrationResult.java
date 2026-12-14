package com.example.ims.entity;

/**
 * [기능 정의] 계측기 교정 판정 결과 열거형입니다.
 * [매핑 테이블명] Enum (`calibration_records.result`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 적합 / 조건부 적합 / 불합격(OOS) 구분
 */
public enum CalibrationResult {
    /** 적합 (Pass) */
    PASS("적합 (Pass)"),
    /** 조건부 적합 (보정표 사용) */
    PASS_WITH_CORRECTION("조건부 적합 (보정표 사용)"),
    /** 불합격 (Fail / OOS) */
    FAIL("불합격 (Fail / OOS)");

    private final String description;

    CalibrationResult(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
