package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 품질 통계 분석(월별 PPM 추이, 제품별 Top 불량률, 클레임 유형·채널 비중) 종합 응답 DTO
 * [사용 위치] QualityAnalyticsController (/api/analytics/summary) 및 품질 통계 대시보드
 * [주의사항] ppm은 백만 개당 불량 수, percentage는 비중(%) 단위
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityAnalyticsSummaryDto {

    // 월별 PPM 추이
    /** 월별 불량률(PPM) 추이 목록 */
    private List<MonthlyPpmItem> monthlyPpmList;

    // 제품별 PPM 불량률 Top 순위
    /** 제품별 불량률(PPM) 상위 목록 */
    private List<ProductPpmItem> topProductPpmList;

    // 클레임 유형별 비중
    /** 클레임 유형별 비중 목록 */
    private List<ClaimCategoryItem> claimCategoryList;

    // 채널별 클레임 비중
    /** 유통 채널별 클레임 비중 목록 */
    private List<ChannelClaimItem> channelClaimList;

    /**
     * [기능 정의] 유통 채널별 클레임 비중 집계 항목 DTO
     * [사용 위치] QualityAnalyticsSummaryDto.channelClaimList
     * [주의사항] percentage는 전체 대비 비중(%)
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChannelClaimItem {
        /** 채널명 (스마트스토어, 올리브영 등) */
        private String channel;        // 채널명 (스마트스토어, 올리브영 등)
        /** 클레임 불량 수량 */
        private long claimQty;        // 불량 수량
        /** 클레임 발생 건수 */
        private int count;            // 건수
        /** 전체 대비 비중 (%) */
        double percentage;            // 비중 (%)
    }

    /**
     * [기능 정의] 월별 입고 대비 클레임 불량률(PPM) 추이 항목 DTO
     * [사용 위치] QualityAnalyticsSummaryDto.monthlyPpmList
     * [주의사항] month는 YYYY-MM 형식
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyPpmItem {
        /** 기준 연월 (YYYY-MM) */
        private String month;         // YYYY-MM
        /** 해당 월 입고 수량 */
        private long inboundQty;     // 입고 수량
        /** 해당 월 클레임 수량 */
        private long claimQty;       // 클레임 발생 수량
        /** 해당 월 클레임 건수 */
        private int claimCount;      // 클레임 건수
        /** 산출 불량률 (PPM) */
        private double ppm;          // 불량률 (PPM)
    }

    /**
     * [기능 정의] 제품별 불량률(PPM) 순위 항목 DTO
     * [사용 위치] QualityAnalyticsSummaryDto.topProductPpmList
     * [주의사항] ppm 기준 내림차순 정렬 제공
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProductPpmItem {
        /** 마스터 제품명 */
        private String productName;  // 마스터 제품명
        /** 누적 입고 수량 */
        private long inboundQty;     // 입고 수량
        /** 누적 클레임 수량 */
        private long claimQty;       // 클레임 수량
        /** 산출 불량률 (PPM) */
        private double ppm;          // 불량률 (PPM)
    }

    /**
     * [기능 정의] 클레임 유형별 비중 집계 항목 DTO
     * [사용 위치] QualityAnalyticsSummaryDto.claimCategoryList
     * [주의사항] percentage는 전체 대비 비중(%)
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClaimCategoryItem {
        /** 클레임 유형 (용기불량, 내용물불량 등) */
        private String category;     // 클레임 유형 (용기불량, 내용물불량 등)
        /** 불량 수량 */
        private long claimQty;       // 불량 수량
        /** 발생 건수 */
        private int count;           // 건수
        /** 전체 대비 비중 (%) */
        private double percentage;   // 비중 (%)
    }
}
