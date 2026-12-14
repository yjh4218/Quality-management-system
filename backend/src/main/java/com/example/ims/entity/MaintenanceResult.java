package com.example.ims.entity;

/**
 * [기능 정의] 설비 보전/수리 작업 완료 판정 결과 열거형입니다.
 * [매핑 테이블명] Enum (`maintenance_records.maintenance_result`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 정상 완료(COMPLETED) / 부품 대기(PARTIAL) / 보전 실패(FAILED) 구분
 */
public enum MaintenanceResult {
    /** 정상 완료 */
    COMPLETED("정상 완료"),
    /** 부품 대기 / 임시 가동 */
    PARTIAL("부품 대기 / 임시 가동"),
    /** 보전 실패 / 재작업 필요 */
    FAILED("보전 실패 / 재작업 필요");

    private final String description;

    MaintenanceResult(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
