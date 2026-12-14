package com.example.ims.entity;

/**
 * [기능 정의] 설비의 품질 영향도 기반 중요도 등급 열거형입니다.
 * [매핑 테이블명] Enum (`equipments.criticality`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 중점관리(HIGH) / 일반관리(MEDIUM) / 보조관리(LOW) 구분
 */
public enum EquipmentCriticality {
    /** 중점관리 (품질직접영향) */
    HIGH("중점관리 (품질직접영향)"),
    /** 일반관리 (공정간접영향) */
    MEDIUM("일반관리 (공정간접영향)"),
    /** 보조관리 (단순보조설비) */
    LOW("보조관리 (단순보조설비)");

    private final String description;

    EquipmentCriticality(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
