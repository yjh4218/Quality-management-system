package com.example.ims.entity;

/**
 * [기능 정의] 설비 및 계측기의 현재 가동 상태 열거형입니다.
 * [매핑 테이블명] Enum (`equipments.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 정상가동 / 점검중 / 교정대기 / 사용중지(OOS) / 폐기 구분
 */
public enum EquipmentStatus {
    /** 정상 가동중 */
    OPERATIONAL("정상 가동중"),
    /** 점검/수리중 */
    UNDER_MAINTENANCE("점검/수리중"),
    /** 교정 대기중 */
    CALIBRATION_PENDING("교정 대기중"),
    /** 사용 중지 (OOS/불합격) */
    OUT_OF_SERVICE("사용 중지 (OOS/불합격)"),
    /** 폐기/불용처리 */
    DECOMMISSIONED("폐기/불용처리");

    private final String description;

    EquipmentStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
