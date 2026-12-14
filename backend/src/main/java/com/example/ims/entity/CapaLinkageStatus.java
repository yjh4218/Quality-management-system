package com.example.ims.entity;

/**
 * [기능 정의] 부적합/이상사례 등에서 CAPA 연계 여부를 나타내는 열거형입니다.
 * [매핑 테이블명] Enum (`non_conformance_reports.capa_status` 등)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] CAPA 불요 / 발행 필요 / 연계 완료 상태 구분
 */
public enum CapaLinkageStatus {
    /** CAPA 불요 (단발성 경미 부적합) */
    NOT_REQUIRED("CAPA 불요 (단발성 경미 부적합)"),
    /** CAPA 발행 필요 (심의/원인조사 후 확정) */
    REQUIRED("CAPA 발행 필요 (심의/원인조사 후 확정)"),
    /** CAPA 연계 완료 (CAPA 번호 발번) */
    LINKED("CAPA 연계 완료 (CAPA 번호 발번)");

    private final String description;

    CapaLinkageStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
