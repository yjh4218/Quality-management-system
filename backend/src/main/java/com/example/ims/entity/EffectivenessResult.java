package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CAPA 조치 완료 후 효과성 검증 결과 열거형입니다.
 * [매핑 테이블명] Enum (`capa_records.effectiveness_result`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 미평가/효과적/부분효과적/비효과적 판정 및 UI 배지 색상 매핑
 */
@Getter
@RequiredArgsConstructor
public enum EffectivenessResult {
    /** 미평가 (검증 대기) */
    NOT_EVALUATED("미평가 (검증 대기)", "#94a3b8"),
    /** 효과적 (목표 달성 - 종결 가능) */
    EFFECTIVE("효과적 (목표 달성 - 종결 가능)", "#10b981"),
    /** 부분 효과적 (보완 조치 필요) */
    PARTIALLY_EFFECTIVE("부분 효과적 (보완 조치 필요)", "#f59e0b"),
    /** 비효과적 (재발생 - 재조사 필수) */
    INEFFECTIVE("비효과적 (재발생 - 재조사 필수)", "#ef4444");

    private final String description;
    private final String color;
}
