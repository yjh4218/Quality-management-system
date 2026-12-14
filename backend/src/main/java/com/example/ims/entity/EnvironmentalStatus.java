package com.example.ims.entity;

/**
 * [기능 정의] 환경 모니터링 측정 결과 판정 상태 열거형입니다.
 * [매핑 테이블명] Enum (`environmental_monitorings.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 정상 적합(NORMAL) / 주의(WARNING_ACTION_LIMIT) / 기준 이탈(OUT_OF_SPEC) 구분
 */
public enum EnvironmentalStatus {
    /** 정상 적합 */
    NORMAL("정상 적합"),
    /** 주의 (경계/조치기준 근접) */
    WARNING_ACTION_LIMIT("주의 (경계/조치기준 근접)"),
    /** 기준 이탈 (OOS / 부적합) */
    OUT_OF_SPEC("기준 이탈 (OOS / 부적합)");

    private final String description;

    EnvironmentalStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
