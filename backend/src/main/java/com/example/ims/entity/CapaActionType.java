package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CAPA 세부 실행 조치 유형 열거형입니다.
 * [매핑 테이블명] Enum (`capa_action_items.action_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 시정/예방/봉쇄/문서개정/교육훈련 구분
 */
@Getter
@RequiredArgsConstructor
public enum CapaActionType {
    /** 시정조치 (재발 방지) */
    CORRECTIVE("시정조치 (재발 방지)"),
    /** 예방조치 (수평 전개) */
    PREVENTIVE("예방조치 (수평 전개)"),
    /** 임시 봉쇄조치 (격리/HOLD) */
    CONTAINMENT("임시 봉쇄조치 (격리/HOLD)"),
    /** 문서 / 절차서 개정 */
    DOCUMENT_REVISION("문서 / 절차서 개정"),
    /** 교육훈련 및 자격부여 */
    TRAINING("교육훈련 및 자격부여");

    private final String description;
}
