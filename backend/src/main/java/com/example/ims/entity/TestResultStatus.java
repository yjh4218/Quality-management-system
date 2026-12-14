package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CSV/밸리데이션 테스트 실행 결과 상태 열거형
 * [매핑 테이블명] Enum (csv_test_protocols 결과 상태 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
@Getter
@RequiredArgsConstructor
public enum TestResultStatus {
    /** 실행 대기 */
    PENDING("실행 대기 (Pending)"),
    /** 적합 (PASS) */
    PASS("적합 (PASS)"),
    /** 부적합 (FAIL) */
    FAIL("부적합 (FAIL)"),
    /** 일탈 수용 */
    DEVIATION_ACCEPTED("일탈 수용 (Deviation Accepted)"),
    /** 검증 면제 */
    WAIVED("검증 면제 (Waived)");

    private final String description;
}
