package com.example.ims.dto;

import lombok.*;

import java.util.Map;

/**
 * [기능 정의] ISO 14971 위험관리 종합 KPI 통계 및 5x5 FMEA 매트릭스 집계 응답 DTO
 * [사용 위치] RiskManagementController (/api/eqms/risk-assessments/kpi) 및 위험관리 대시보드
 * [주의사항] 매트릭스 키는 "S{심각도}_P{발생확률}" 형식 (예: "S4_P3")
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RiskKpiResponse {

    /** 전체 위험평가 파일 수 */
    private long totalAssessments;
    /** 전체 식별 위해요인 항목 수 */
    private long totalHazards;
    /** 통제 완료된 위해요인 수 */
    private long completedControls;
    /** 잔여 수용불가 위험 건수 */
    private long unacceptableRisks;
    /** 잔여위험 수용 가능 비율 (%) */
    private double residualAcceptableRate;
    /** 검토 대기 중인 평가 건수 */
    private long pendingReviewCount;

    /**
     * 5x5 FMEA 초기 위험 매트릭스 좌표 집계 (key: "S{sev}_P{prob}")
     */
    private Map<String, Integer> initialMatrix;

    /**
     * 5x5 FMEA 통제 후 잔여 위험 매트릭스 좌표 집계 (key: "S{sev}_P{prob}")
     */
    private Map<String, Integer> residualMatrix;
}
