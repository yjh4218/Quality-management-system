package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CAPA 위험도 등급(Critical/High/Medium/Low) 열거형입니다.
 * [매핑 테이블명] Enum (`capa_records.risk_level`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 위험도별 UI 배지 색상 코드 매핑
 */
@Getter
@RequiredArgsConstructor
public enum CapaRiskLevel {
    /** 치명적 (Critical) */
    CRITICAL("치명적 (Critical)", "#ef4444"),
    /** 높음 (High) */
    HIGH("높음 (High)", "#f97316"),
    /** 보통 (Medium) */
    MEDIUM("보통 (Medium)", "#eab308"),
    /** 낮음 (Low) */
    LOW("낮음 (Low)", "#3b82f6");

    private final String description;
    private final String color;
}
