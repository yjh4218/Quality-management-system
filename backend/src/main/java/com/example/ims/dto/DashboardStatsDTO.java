package com.example.ims.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.Map;

/**
 * [기능 정의] 대시보드 품질·클레임·감리 통합 통계 차트 응답 DTO
 * [사용 위치] DashboardController 및 대시보드 차트 위젯
 * [주의사항] qualityPassRate는 백분율(%) 수치
 */
@Getter
@Builder
public class DashboardStatsDTO {
    /** 입고 품질 합격률 (%) */
    private double qualityPassRate;
    /** 전체 입고 품질 검사 건수 */
    private long qualityTotal;
    /** 당월 클레임 발생 건수 */
    private long claimCountThisMonth;
    /** 클레임 유형별 분포 맵 */
    private Map<String, Long> claimByCategory;
    /** 감사 등급별 분포 맵 */
    private Map<String, Long> auditGradeDistribution;
    /** 생산감리 진행 상태별 분포 맵 */
    private Map<String, Long> productionAuditStatus;
}
