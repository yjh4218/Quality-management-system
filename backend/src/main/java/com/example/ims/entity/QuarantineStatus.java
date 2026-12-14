package com.example.ims.entity;

/**
 * [기능 정의] 부적합품 격리 및 통제 상태 열거형
 * [매핑 테이블명] Enum (NCR 부적합 보고서 격리 상태 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum (ISO 13485 §8.3 / ISO 22716 §8.4 기준)
 */
public enum QuarantineStatus {
    /** 물리적 격리 보관 중 (격리창고 입고) */
    QUARANTINED("물리적 격리 보관 중 (격리창고 입고)"),
    /** 부적합 식별표 부착 및 사용 보류(HOLD) */
    TAGGED_HOLD("부적합 식별표 부착 및 사용 보류(HOLD)"),
    /** 미격리 (조치 대상 아님/현장 보관) */
    NOT_QUARANTINED("미격리 (조치 대상 아님/현장 보관)"),
    /** 격리 해제 (처리 승인 또는 종결) */
    RELEASED_FROM_QUARANTINE("격리 해제 (처리 승인 또는 종결)");

    private final String description;

    QuarantineStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
