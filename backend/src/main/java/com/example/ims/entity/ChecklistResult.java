package com.example.ims.entity;

/**
 * [기능 정의] 내부심사 체크리스트 항목 판정 결과 열거형입니다.
 * [매핑 테이블명] Enum (`audit_checklists.result`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 적합(CONFORMING) / 부적합(NON_CONFORMING) / 해당없음(NOT_APPLICABLE) 구분
 */
public enum ChecklistResult {
    /** 적합 */
    CONFORMING("적합"),
    /** 부적합 */
    NON_CONFORMING("부적합"),
    /** 해당없음 (N/A) */
    NOT_APPLICABLE("해당없음 (N/A)");

    private final String description;

    ChecklistResult(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
