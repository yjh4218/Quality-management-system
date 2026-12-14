package com.example.ims.entity;

/**
 * [기능 정의] 교육훈련 효과성 평가 결과(ISO 13485:2016 §6.2(c)) 열거형입니다.
 * [매핑 테이블명] Enum (`training_records.effectiveness_evaluation`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 유효함(EFFECTIVE) / 재교육필요(NEEDS_RETRAINING) / 평가대기(PENDING) 구분
 */
public enum EffectivenessEvaluation {
    /** 유효함 (업무 역량 입증) */
    EFFECTIVE("유효함 (업무 역량 입증)"),
    /** 재교육 필요 (현장 부적합 발생 등) */
    NEEDS_RETRAINING("재교육 필요 (현장 부적합 발생 등)"),
    /** 효과성 평가 대기 */
    PENDING("효과성 평가 대기");

    private final String description;

    EffectivenessEvaluation(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
