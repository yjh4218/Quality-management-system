package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] NCR(부적합품 관리) 화면 상단 KPI 요약 통계 응답 DTO
 * [사용 위치] NonConformanceController (/api/eqms/ncr/kpi) 및 NCR 대시보드 카드
 * [주의사항] closedRatePercent는 전체 대비 종결 완료 비율(%) 수치
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrKpiResponse {

    /** 전체 NCR 건수 */
    private long totalNcrCount;
    /** 미종결(진행 중) NCR 건수 */
    private long openNcrCount;
    /** 격리 보관 중인 NCR 건수 */
    private long quarantinedCount;
    /** 재작업/특채 처리 건수 */
    private long reworkConcessionCount;
    /** CAPA 연계 건수 */
    private long capaLinkedCount;
    /** 종결 완료율 (%) */
    private double closedRatePercent;
}
