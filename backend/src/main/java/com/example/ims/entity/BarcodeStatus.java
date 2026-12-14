package com.example.ims.entity;

import lombok.Getter;

/**
 * [기능 정의] 바코드 라벨 발행 상태를 정의하는 열거형입니다.
 * [매핑 테이블명] Enum (`barcode_records.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 유효/인쇄완료/폐기 상태 및 UI 배지 색상 매핑
 */
@Getter
public enum BarcodeStatus {
    /** 현재 사용 중인 유효 바코드 라벨 */
    ACTIVE("유효", "현재 사용 중인 유효 바코드 라벨", "#10b981"),
    /** 라벨 프린터 출력 완료 */
    PRINTED("인쇄완료", "라벨 프린터 출력 완료", "#3b82f6"),
    /** 만료 또는 오류로 인한 무효화 */
    INACTIVE("폐기/무효", "만료 또는 오류로 인한 무효화", "#94a3b8");

    private final String description;
    private final String detail;
    private final String color;

    BarcodeStatus(String description, String detail, String color) {
        this.description = description;
        this.detail = detail;
        this.color = color;
    }
}
