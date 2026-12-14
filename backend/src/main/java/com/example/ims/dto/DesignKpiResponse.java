package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * [기능 정의] 설계개발 관리(DHF/RTM) 상단 KPI 요약 및 단계별 분포 통계 응답 DTO
 * [사용 위치] DesignControlController (/api/eqms/design-controls/kpi) 및 설계개발 대시보드
 * [주의사항] overallVerificationPassRate, overallTraceabilityRate는 백분율(%) 단위
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignKpiResponse {

    /** 전체 설계개발 프로젝트 수 */
    private long totalProjects;
    /** 진행 중 프로젝트 수 */
    private long activeProjects;
    /** 전체 검증 합격률 (%) */
    private double overallVerificationPassRate;
    /** 전체 요구사항 추적성 달성률 (%) */
    private double overallTraceabilityRate;
    /** 작성/진행 중(OPEN) DHF 건수 */
    private long openDhfCount;
    /** 동결(FROZEN) DHF 건수 */
    private long frozenDhfCount;
    /** 게이트 심의 대기 건수 */
    private long pendingReviewCount;
    /** 전체 설계 통제 항목 수 */
    private long totalControlItems;

    /** 설계 단계별 분포 맵 */
    private Map<String, Long> phaseDistribution;
    /** 프로젝트 상태별 분포 맵 */
    private Map<String, Long> statusDistribution;
    /** 검증 결과별 분포 맵 */
    private Map<String, Long> verificationResultDistribution;
}
