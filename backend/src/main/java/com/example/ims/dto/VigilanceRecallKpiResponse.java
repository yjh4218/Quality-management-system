package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] 이상사례 보고(Vigilance) 및 제품 회수(Recall) 대시보드 KPI 요약 응답 DTO
 * [사용 위치] VigilanceRecallController (/api/eqms/vigilance/kpi) 및 이상사례·회수 대시보드
 * [주의사항] avgRecoveryRate는 회수 수량 평균 회수율(%) 수치
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VigilanceRecallKpiResponse {

    // Vigilance KPIs
    /** 전체 이상사례 보고 건수 */
    private long totalVigilanceReports;
    /** 작성 중(기안) 보고서 건수 */
    private long draftReports;
    /** 법정 기한 초과(지연) 보고서 건수 */
    private long overdueReports;
    /** 법정 기한 임박 보고서 건수 */
    private long dueSoonReports;
    /** 규제기관 제출 완료 건수 */
    private long submittedReports;
    /** CAPA 연계 보고서 건수 */
    private long capaLinkedReports;

    // Recall KPIs
    /** 전체 제품 회수 건수 */
    private long totalRecalls;
    /** 진행 중 회수 건수 */
    private long activeRecalls;
    /** 종결 완료 회수 건수 */
    private long completedRecalls;
    /** 1등급(최고 위해성) 회수 건수 */
    private long class1Recalls;
    /** 평균 회수율 (%) */
    private double avgRecoveryRate;
}
