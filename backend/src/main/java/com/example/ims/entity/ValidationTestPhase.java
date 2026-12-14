package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] 설비/컴퓨터화 시스템 밸리데이션 적격성 평가 단계(IQ/OQ/PQ) 열거형
 * [매핑 테이블명] Enum (csv_test_protocols 시험 단계 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
@Getter
@RequiredArgsConstructor
public enum ValidationTestPhase {
    /** 설치 적격성평가 (Installation Qualification) */
    IQ("설치 적격성평가 (Installation Qualification)"),
    /** 운전 적격성평가 (Operational Qualification) */
    OQ("운전 적격성평가 (Operational Qualification)"),
    /** 성능 적격성평가 (Performance Qualification) */
    PQ("성능 적격성평가 (Performance Qualification)");

    private final String description;
}
