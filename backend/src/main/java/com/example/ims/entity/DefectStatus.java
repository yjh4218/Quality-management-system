package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] CSV 테스트 결함 조치 상태 열거형입니다.
 * [매핑 테이블명] Enum (`csv_defect_records.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 미해결(OPEN) → 조치완료(RESOLVED) / 잔여리스크수용(ACCEPTED_RISK) 전이
 */
@Getter
@RequiredArgsConstructor
public enum DefectStatus {
    /** 미해결 (Open - 조치 진행 중) */
    OPEN("미해결 (Open - 조치 진행 중)"),
    /** 조치 완료 (Resolved - 재시험 합격) */
    RESOLVED("조치 완료 (Resolved - 재시험 합격)"),
    /** 잔여 리스크 수용 (Accepted Risk - 변경관리/경영승인) */
    ACCEPTED_RISK("잔여 리스크 수용 (Accepted Risk - 변경관리/경영승인)");

    private final String description;
}
