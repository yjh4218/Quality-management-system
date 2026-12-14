package com.example.ims.entity;

/**
 * [기능 정의] 이상사례 보고 발생 출처(근원 모듈) 열거형
 * [매핑 테이블명] Enum (vigilance_reports.source_type 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum VigilanceSourceType {
    /** 고객 불만 / 시판 후 조사 */
    COMPLAINT("고객 불만 / 시판 후 조사"),
    /** 내부 부적합품 보고 */
    NCR("내부 부적합품 보고"),
    /** 시정 및 예방조치 */
    CAPA("시정 및 예방조치"),
    /** 임상시험 / PMS */
    CLINICAL_TRIAL("임상시험 / PMS"),
    /** 내부심사 / 모니터링 */
    INTERNAL_AUDIT("내부심사 / 모니터링"),
    /** 학술문헌 / 규제당국 통지 */
    LITERATURE("학술문헌 / 규제당국 통지");

    private final String description;

    VigilanceSourceType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
