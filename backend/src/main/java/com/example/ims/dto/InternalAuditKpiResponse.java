package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] 내부심사 및 경영검토(MR) 대시보드 KPI 요약 응답 DTO
 * [사용 위치] InternalAuditController (/api/eqms/internal-audits/kpi) 및 내부심사 대시보드
 * [주의사항] auditExecutionRate는 연간 계획 대비 실행률(%) 수치
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InternalAuditKpiResponse {

    /** 연간 계획된 내부심사 건수 */
    private long annualPlannedAudits;
    /** 완료된 내부심사 건수 */
    private long completedAudits;
    /** 심사 계획 실행률 (%) */
    private double auditExecutionRate;
    /** 현재 진행 중인 심사 건수 */
    private long inProgressAudits;
    /** 미종결 지적사항 건수 */
    private long openFindings;
    /** 중/치명 부적합 지적사항 건수 */
    private long criticalMajorFindings;
    /** CAPA 연계된 지적사항 건수 */
    private long capaLinkedFindings;
    /** 최근 경영검토(MR) 승인 완료 여부 */
    private boolean recentReviewApproved;
    /** 차기 경영검토 예정일 문자열 */
    private String nextReviewDueDate;
}
