package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] GAMP 5 컴퓨터 시스템 밸리데이션(CSV) 소프트웨어 분류 카테고리 열거형입니다.
 * [매핑 테이블명] Enum (`csv_validation_projects.gamp_category`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] Category 3(표준 비설정) / Category 4(설정 가능) / Category 5(맞춤 개발) 구분
 */
@Getter
@RequiredArgsConstructor
public enum GampCategory {
    /** 카테고리 3: 표준 비설정 소프트웨어 (Non-Configured COTS) */
    CATEGORY_3_NON_CONFIGURED("카테고리 3: 표준 비설정 소프트웨어 (Non-Configured COTS)"),
    /** 카테고리 4: 설정 가능 소프트웨어 (Configured Products) */
    CATEGORY_4_CONFIGURED("카테고리 4: 설정 가능 소프트웨어 (Configured Products)"),
    /** 카테고리 5: 맞춤 개발 소프트웨어 (Custom Applications / eQMS Bespoke) */
    CATEGORY_5_CUSTOM("카테고리 5: 맞춤 개발 소프트웨어 (Custom Applications / eQMS Bespoke)");

    private final String description;
}
