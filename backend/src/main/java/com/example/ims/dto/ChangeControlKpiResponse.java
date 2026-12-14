package com.example.ims.dto;

import lombok.*;

import java.util.Map;

/**
 * [기능 정의] 변경관리 6대 KPI 요약 및 카테고리/상태/긴급도 분포 통계 응답 DTO
 * [사용 위치] ChangeControlController (/api/quality/change-controls/kpi) 및 변경관리 대시보드
 * [주의사항] effectivenessPassRate는 백분율(%) 단위
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChangeControlKpiResponse {

    /** 전체 변경 건수 */
    private long totalChanges;                // 전체 변경 건수
    /** 진행 중 변경 건수 */
    private long activeChanges;               // 진행 중 변경 건수
    /** CCB 심의 대기 건수 */
    private long ccbPendingCount;             // CCB 심의 대기 건수
    /** 효과성 검증 적합률 (%) */
    private double effectivenessPassRate;     // 효과성 검증 적합률 (%)
    /** 긴급 변경 건수 */
    private long emergencyCount;              // 긴급 변경 건수
    /** 종결 완료 건수 */
    private long closedChanges;               // 종결 완료 건수

    /** 변경 카테고리별 분포 맵 */
    private Map<String, Long> categoryDistribution;     // 카테고리별 분포
    /** 8단계 진행 상태별 분포 맵 */
    private Map<String, Long> statusDistribution;       // 8단계 상태별 분포
    /** 긴급도별 분포 맵 */
    private Map<String, Long> urgencyDistribution;      // 긴급도별 분포
}
