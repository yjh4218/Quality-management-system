package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CSV 테스트 결함 심각도 등급 열거형입니다.
 * [매핑 테이블명] Enum (`csv_defect_records.severity`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] CRITICAL(시스템 중단/규제 위반) / MAJOR(핵심 가드 오작동) / MINOR(UI/텍스트) 구분
 */
@Getter
@RequiredArgsConstructor
public enum DefectSeverity {
    /** 치명적 (Critical - 시스템 중단 / 데이터 유실 / 규제 위반) */
    CRITICAL("치명적 (Critical - 시스템 중단 / 데이터 유실 / 규제 위반)"),
    /** 중대 (Major - 핵심 비즈니스 가드 오작동 / 결재 통제 오류) */
    MAJOR("중대 (Major - 핵심 비즈니스 가드 오작동 / 결재 통제 오류)"),
    /** 경미 (Minor - UI/UX 결함 / 표시 오류 / 단순 텍스트) */
    MINOR("경미 (Minor - UI/UX 결함 / 표시 오류 / 단순 텍스트)");

    private final String description;
}
