package com.example.ims.entity;

/**
 * [기능 정의] 설비 보전 및 밸리데이션 작업 유형 열거형입니다.
 * [매핑 테이블명] Enum (`maintenance_records.maintenance_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 정기 예방보전(PM) / 고장 수리(BM) / 적격성평가(IQ/OQ/PQ) 구분
 */
public enum MaintenanceType {
    /** 정기 예방보전 (PM) */
    PREVENTIVE_PM("정기 예방보전 (PM)"),
    /** 고장 수리 (BM) */
    CORRECTIVE_BREAKDOWN("고장 수리 (BM)"),
    /** 적격성평가/밸리데이션 (IQ/OQ/PQ) */
    VALIDATION_IQ_OQ("적격성평가/밸리데이션 (IQ/OQ/PQ)");

    private final String description;

    MaintenanceType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
