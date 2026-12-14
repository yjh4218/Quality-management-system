package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] LOT별 불량률(PPM) 및 Z-Score 통계적 이상치 분석 결과 응답 DTO
 * [사용 위치] QualityAnalyticsController (/api/analytics/lot-ppm) 및 품질 통계 분석 화면
 * [주의사항] ppm은 백만 개당 불량 수(Parts Per Million) 단위, zScore로 LOT 기인 이상 여부 판정
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotPpmAnalysisDto {

    /**
     * [기능 정의] LOT PPM 통계 판정 상태 열거형
     * [사용 위치] LotPpmAnalysisDto.status
     * [주의사항] 샘플 수 부족 시 INSUFFICIENT_SAMPLE로 판정 보류
     */
    public enum LotPpmStatus {
        /** 정상 범위 */
        NORMAL,                // 정상
        /** 샘플 부족 (판단 보류) */
        INSUFFICIENT_SAMPLE,   // 샘플 부족 (판단 보류)
        /** 통계적 이상 (LOT 원인 가능성 높음) */
        STATISTICAL_ANOMALY    // 통계적 이상 (LOT 원인 가능성 높음)
    }

    /** 품목 코드 */
    private String itemCode;
    /** 입고 기준 품목명 */
    private String productName;
    /** 마스터 등록 품목명 */
    private String masterProductName;
    /** 분석 대상 LOT 번호 */
    private String lotNumber;
    /** 해당 LOT 총 입고 수량 */
    private long inboundQty;
    /** 해당 LOT 클레임/불량 수량 */
    private long claimQty;
    /** 해당 LOT 클레임 발생 건수 */
    private int claimCount;
    /** 산출 불량률 (PPM) */
    private double ppm;
    /** 품목 전체 기준선 불량률 (Baseline PPM) */
    private double baselinePpm;
    /** 기준선 대비 Z-Score 표준편차 점수 */
    private double zScore;
    /** 통계적 판정 상태 */
    private LotPpmStatus status;
    /** 판정 상세 안내 메시지 */
    private String statusMessage;
}
