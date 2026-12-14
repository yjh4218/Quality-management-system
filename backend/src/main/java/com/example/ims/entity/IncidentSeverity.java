package com.example.ims.entity;

/**
 * [기능 정의] 의료기기/화장품 이상사례 중대성(Seriousness) 평가 등급 열거형입니다.
 * [매핑 테이블명] Enum (`vigilance_reports.severity`, `complaint_safety_evaluations`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 사망·생명위협·입원·영구장애·선천적기형·기능부전·기타 중대 위해 구분
 */
public enum IncidentSeverity {
    /** 사망 */
    DEATH("사망"),
    /** 생명 위협 */
    LIFE_THREATENING("생명 위협"),
    /** 입원 또는 입원 연장 */
    HOSPITALIZATION("입원 또는 입원 연장"),
    /** 영구적 장애 또는 기능 상실 */
    PERMANENT_DISABILITY("영구적 장애 또는 기능 상실"),
    /** 선천적 기형/이상 */
    CONGENITAL_ANOMALY("선천적 기형/이상"),
    /** 기능부전 (재발 시 사망/손상 우려) */
    MALFUNCTION_RISK("기능부전 (재발 시 사망/손상 우려)"),
    /** 기타 중대한 건강상 위해 */
    OTHER_SERIOUS("기타 중대한 건강상 위해");

    private final String description;

    IncidentSeverity(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
