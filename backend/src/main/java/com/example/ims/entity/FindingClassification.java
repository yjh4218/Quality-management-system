package com.example.ims.entity;

/**
 * [기능 정의] 내부심사 지적사항 심각도 분류 열거형입니다.
 * [매핑 테이블명] Enum (`audit_findings.classification`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 중대(CRITICAL) / 주요(MAJOR) / 경미(MINOR) / 권고(OBSERVATION) 구분
 */
public enum FindingClassification {
    /** 중대 부적합 (Critical) */
    CRITICAL("중대 부적합 (Critical)"),
    /** 주요 부적합 (Major) */
    MAJOR("주요 부적합 (Major)"),
    /** 경미 부적합 (Minor) */
    MINOR("경미 부적합 (Minor)"),
    /** 권고/관찰사항 (Observation) */
    OBSERVATION("권고/관찰사항 (Observation)");

    private final String description;

    FindingClassification(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
