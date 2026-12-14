package com.example.ims.dto;

import lombok.*;

import java.math.BigDecimal;

/**
 * [기능 정의] LOT 추적성 및 외부 연계 대사 대시보드 KPI 요약 응답 DTO
 * [사용 위치] TraceabilityController (/api/eqms/traceability/kpi) 및 추적성 대시보드 카드
 * [주의사항] traceabilityIntegrityRate 및 integrationSuccessRate는 백분율(%) 수치
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraceabilityKpiResponse {

    /** 총 관리 LOT 수 */
    private long totalBatches;              // 총 관리 LOT 수
    /** 완제품/출하 LOT 수 */
    private long finishedGoodsBatches;       // 완제품/출하 LOT 수
    /** 원료/포장재 LOT 수 */
    private long rawMaterialBatches;        // 원료/포장재 LOT 수
    /** 양방향 추적 무결성 비율 (%) */
    private BigDecimal traceabilityIntegrityRate; // 양방향 추적 무결성 (%)
    /** 외부 시스템 연계 성공률 (%) */
    private BigDecimal integrationSuccessRate;    // 외부연계 성공률 (%)
    /** 수기 대사 요망 및 불일치 건수 */
    private long pendingReconciliationCount;     // 대사 요망/불일치 건수
}
