package com.example.ims.entity;

/**
 * [기능 정의] 변경관리 효과성 검증 결과 상태 열거형입니다.
 * [매핑 테이블명] Enum (`change_requests.effectiveness_status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 효과성입증 / 효과성미흡 / 평가대기 / 해당없음 구분
 */
public enum EffectivenessStatus {
    /** 효과성 입증 (적합) */
    EFFECTIVE("효과성 입증 (적합)"),
    /** 효과성 미흡 (부적합/재검토) */
    INEFFICIENT("효과성 미흡 (부적합/재검토)"),
    /** 평가 대기 중 */
    PENDING("평가 대기 중"),
    /** 해당 없음 */
    NOT_APPLICABLE("해당 없음");

    private final String description;

    EffectivenessStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
