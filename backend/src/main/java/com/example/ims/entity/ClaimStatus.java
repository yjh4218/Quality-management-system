package com.example.ims.entity;

/**
 * [기능 정의] 고객 클레임 처리 단계(0~4단계)를 정의하는 열거형입니다.
 * [매핑 테이블명] Enum (클레임 상태 표기 변환용)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 접수 → 클레임접수 → 원인분석/개선방안 → 재발방지 → 종결 순차 전이
 */
public enum ClaimStatus {
    /** 0. 접수 */
    RECEIPT("0. 접수"),
    /** 1. 클레임 접수 */
    CLAIM_RECEIPT("1. 클레임 접수"),
    /** 2. 원인분석/개선방안 */
    ROOT_CAUSE("2. 원인분석/개선방안"),
    /** 3. 재발방지 수립/적용 */
    PREVENTATIVE("3. 재발방지 수립/적용"),
    /** 4. 클레임 종결 */
    TERMINATED("4. 클레임 종결");

    private final String value;

    ClaimStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return this.value;
    }

    public static ClaimStatus fromValue(String value) {
        for (ClaimStatus status : ClaimStatus.values()) {
            if (status.getValue().equals(value)) {
                return status;
            }
        }
        return RECEIPT; // 기본값
    }
}
