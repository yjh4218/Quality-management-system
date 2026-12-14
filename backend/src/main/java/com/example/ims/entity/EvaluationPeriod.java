package com.example.ims.entity;

/**
 * [기능 정의] 협력사 정기·수시 품질 평가 주기 열거형입니다.
 * [매핑 테이블명] Enum (`supplier_evaluations.evaluation_period`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 1~4분기(Q1~Q4) / 연간 종합평가(ANNUAL) / 특별 수시평가(SPECIAL) 구분
 */
public enum EvaluationPeriod {
    /** 1분기 정기평가 */
    Q1("1분기 정기평가"),
    /** 2분기 정기평가 */
    Q2("2분기 정기평가"),
    /** 3분기 정기평가 */
    Q3("3분기 정기평가"),
    /** 4분기 정기평가 */
    Q4("4분기 정기평가"),
    /** 연간 정기 종합평가 */
    ANNUAL("연간 정기 종합평가"),
    /** 특별/비정기 수시평가 */
    SPECIAL("특별/비정기 수시평가");

    private final String description;

    EvaluationPeriod(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
