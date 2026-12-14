package com.example.ims.entity;

/**
 * [기능 정의] 이상사례 규제당국 제출 진행 상태 열거형
 * [매핑 테이블명] Enum (vigilance_reports.submission_status 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum VigilanceSubmissionStatus {
    /** 작성 중 / 기안 */
    DRAFT("작성 중 / 기안"),
    /** 보고 완료 (제출) */
    SUBMITTED("보고 완료 (제출)"),
    /** 규제당국 접수 완료 */
    ACKNOWLEDGED("규제당국 접수 완료"),
    /** 보완 요구 / 추가 조사 중 */
    FOLLOW_UP_REQUIRED("보완 요구 / 추가 조사 중"),
    /** 최종 종결 */
    CLOSED("최종 종결");

    private final String description;

    VigilanceSubmissionStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
