package com.example.ims.entity;

/**
 * [기능 정의] 필수서류 갱신 주기(주간/월간/분기/반기/연간) 및 개월 수 정의 열거형입니다.
 * [매핑 테이블명] Enum (서류 갱신 주기 계산용)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 차기 만료예정일(`next_due_date`) 산정 기준 개월 수 제공
 */
public enum DocumentPeriod {
    /** 주간 (0개월) */
    WEEKLY(0),
    /** 월간 (1개월) */
    MONTHLY(1),
    /** 분기 (3개월) */
    QUARTERLY(3),
    /** 반기 (6개월) */
    HALF_YEARLY(6),
    /** 연간 (12개월) */
    YEARLY(12);

    private final int months;

    DocumentPeriod(int months) {
        this.months = months;
    }

    public int getMonths() {
        return this.months;
    }
}
