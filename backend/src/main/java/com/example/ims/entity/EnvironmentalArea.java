package com.example.ims.entity;

/**
 * [기능 정의] 청정실 및 작업환경 모니터링 대상 구역 열거형입니다.
 * [매핑 테이블명] Enum (`environmental_monitorings.area`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] Grade C/D 청정실, 칭량실, 포장실, 보관소, QC 시험실 구역 구분
 */
public enum EnvironmentalArea {
    /** 청정실 Grade C (조제실) */
    CLEANROOM_GRADE_C("청정실 Grade C (조제실)"),
    /** 청정실 Grade D (충전실) */
    CLEANROOM_GRADE_D("청정실 Grade D (충전실)"),
    /** 원료 칭량실 (칭량부스) */
    WEIGHING_ROOM("원료 칭량실 (칭량부스)"),
    /** 포장실 (일반제조구역) */
    PACKAGING_AREA("포장실 (일반제조구역)"),
    /** 보관소 (온·습도 관리구역) */
    WAREHOUSE("보관소 (온·습도 관리구역)"),
    /** 품질관리 시험실 (이화학/미생물) */
    QC_LAB("품질관리 시험실 (이화학/미생물)");

    private final String description;

    EnvironmentalArea(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
