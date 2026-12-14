package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] CAPA 관리 화면 상단 KPI 요약 통계 응답 DTO
 * [사용 위치] CapaController (/api/eqms/capa/kpi) 및 CAPA 대시보드 카드
 * [주의사항] closureEffectivenessRate는 백분율(%) 수치
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CapaKpiResponse {

    /** 전체 CAPA 건수 */
    private long totalCapas;
    /** 진행 중 CAPA 건수 */
    private long inProgressCapas;
    /** 효과성 검증 대기 건수 */
    private long pendingEffectivenessCapas;
    /** 기한 초과(지연) CAPA 건수 */
    private long overdueCapas;
    /** 치명/고위험 CAPA 건수 */
    private long criticalOrHighRiskCapas;
    /** 효과적 종결 완료 건수 */
    private long closedEffectiveCapas;
    /** 종결 효과성 적합률 (%) */
    private double closureEffectivenessRate;
}
