package com.example.ims.entity;

/**
 * [기능 정의] 품질 교육훈련 이수 평가 방식 열거형입니다.
 * [매핑 테이블명] Enum (`training_records.evaluation_method`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 필기시험 / 실기·현장평가 / 결과보고서 / 출석확인 구분
 */
public enum EvaluationMethod {
    /** 필기 시험 */
    WRITTEN_TEST("필기 시험"),
    /** 실기/현장 평가 */
    PRACTICAL_EVALUATION("실기/현장 평가"),
    /** 결과보고서 제출 */
    REPORT("결과보고서 제출"),
    /** 출석 확인 */
    ATTENDANCE_ONLY("출석 확인");

    private final String description;

    EvaluationMethod(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
