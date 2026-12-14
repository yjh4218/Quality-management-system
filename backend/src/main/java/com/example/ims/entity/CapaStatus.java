package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CAPA 진행 단계 라이프사이클 상태 열거형입니다.
 * [매핑 테이블명] Enum (`capa_records.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 발의 → 원인조사 → 계획수립 → 실행 → 효과성검증 → 종결/무효화 전이
 */
@Getter
@RequiredArgsConstructor
public enum CapaStatus {
    /** 발의 / 접수 */
    INITIATED("발의 / 접수", "#3b82f6"),
    /** 원인조사 중 */
    UNDER_INVESTIGATION("원인조사 중", "#8b5cf6"),
    /** 조치계획 수립 */
    ACTION_PLANNING("조치계획 수립", "#f59e0b"),
    /** 조치 실행 중 */
    IMPLEMENTATION("조치 실행 중", "#06b6d4"),
    /** 효과성 검증 중 */
    EFFECTIVENESS_REVIEW("효과성 검증 중", "#ec4899"),
    /** 공식 종결 */
    CLOSED("공식 종결", "#10b981"),
    /** 무효화 */
    VOID("무효화", "#64748b");

    private final String description;
    private final String color;
}
