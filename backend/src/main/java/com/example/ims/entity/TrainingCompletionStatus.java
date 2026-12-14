package com.example.ims.entity;

/**
 * [기능 정의] 교육 이수 진행 상태 열거형
 * [매핑 테이블명] Enum (training_records 이수 상태 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum TrainingCompletionStatus {
    /** 교육 예정 */
    SCHEDULED("교육 예정"),
    /** 진행 중 */
    IN_PROGRESS("진행 중"),
    /** 이수 완료 */
    COMPLETED("이수 완료"),
    /** 미달/재평가 필요 */
    FAILED("미달/재평가 필요"),
    /** 유효기간 만료 */
    EXPIRED("유효기간 만료");

    private final String description;

    TrainingCompletionStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
