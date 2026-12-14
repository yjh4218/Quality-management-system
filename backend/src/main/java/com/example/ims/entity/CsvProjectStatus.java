package com.example.ims.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * [기능 정의] GAMP 5 CSV 밸리데이션 프로젝트 진행 단계 열거형입니다.
 * [매핑 테이블명] Enum (`csv_validation_projects.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 계획수립 → 프로토콜개발 → IQ → OQ → PQ → VSR → Go-Live승인 → 정식운영 전이
 */
@Getter
@RequiredArgsConstructor
public enum CsvProjectStatus {
    /** 계획 수립 (Planning) */
    PLANNING("계획 수립 (Planning)"),
    /** 프로토콜 개발 (Protocol Development) */
    PROTOCOL_DEVELOPMENT("프로토콜 개발 (Protocol Development)"),
    /** 설치 적격성(IQ) 실행 */
    IQ_EXECUTING("설치 적격성(IQ) 실행 (IQ Executing)"),
    /** 운전 적격성(OQ) 실행 */
    OQ_EXECUTING("운전 적격성(OQ) 실행 (OQ Executing)"),
    /** 성능 적격성(PQ) 실행 */
    PQ_EXECUTING("성능 적격성(PQ) 실행 (PQ Executing)"),
    /** 종합보고서 작성 (VSR Reporting) */
    VSR_REPORTING("종합보고서 작성 (VSR Reporting)"),
    /** 운영 승인 완료 (Go-Live Approved) */
    GO_LIVE_APPROVED("운영 승인 완료 (Go-Live Approved)"),
    /** 정식 운영 중 (Operational / In Service) */
    OPERATIONAL("정식 운영 중 (Operational / In Service)");

    private final String description;
}
