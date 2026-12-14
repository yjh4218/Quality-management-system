package com.example.ims.entity;

import lombok.Getter;

/**
 * [기능 정의] 외부 시스템 연계 데이터 전송 프로토콜/방식 열거형
 * [매핑 테이블명] Enum (external_integration_logs 전송 방식 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
@Getter
public enum TransferProtocol {
    /** REST API 실시간/웹훅 연동 */
    REST_API("REST API (실시간/Mock)", "JSON 기반 실시간 웹훅 또는 REST 인터페이스"),
    /** CSV/엑셀 일괄 배치 업로드 */
    CSV_BATCH("CSV/엑셀 일괄 배치", "정기 파일 업로드 및 일괄 파싱"),
    /** 품질 책임자 수기 대사 및 직접 승인 */
    MANUAL_RECONCILIATION("수기 대사 (품질 승인)", "품질 책임자가 외부 시스템 출력물과 대사 후 직접 승인");

    private final String description;
    private final String detail;

    TransferProtocol(String description, String detail) {
        this.description = description;
        this.detail = detail;
    }
}
