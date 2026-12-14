package com.example.ims.entity;

/**
 * [기능 정의] 제품 회수 진행 단계 상태 열거형
 * [매핑 테이블명] Enum (product_recalls 상태 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum RecallStatus {
    /** 회수 발의 및 계획수립 */
    INITIATED("회수 발의 및 계획수립"),
    /** 규제당국 회수계획 보고 */
    AUTHORITY_NOTIFIED("규제당국 회수계획 보고"),
    /** 거래처/소비자 회수 공표 */
    CUSTOMER_NOTIFIED("거래처/소비자 회수 공표"),
    /** 회수 진행 및 수거·격리 */
    IN_RECALL("회수 진행 및 수거·격리"),
    /** 회수 수량 대사 및 폐기 */
    RECONCILIATION("회수 수량 대사 및 폐기"),
    /** 회수 완료 및 최종 종결 */
    COMPLETED("회수 완료 및 최종 종결"),
    /** 회수 취소 */
    CANCELLED("회수 취소");

    private final String description;

    RecallStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
