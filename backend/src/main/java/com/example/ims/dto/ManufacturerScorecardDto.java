package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] 제조사별 품질 감리·클레임 감점 기반 종합 스코어카드 응답 DTO
 * [사용 위치] QualityAnalyticsController (/api/analytics/manufacturer-scorecard) 및 품질 통계 화면
 * [주의사항] finalScore 기준으로 grade(A, B, C, D) 산출
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManufacturerScorecardDto {
    /** 제조사 ID */
    private Long manufacturerId;
    /** 제조사명 */
    private String manufacturerName;
    /** 생산감리/품질평가 횟수 */
    private int auditCount;
    /** 평균 감리 점수 */
    private double averageAuditScore;
    /** 클레임 발생 건수 */
    private int claimCount;
    /** 클레임 감점 점수 */
    private double claimDeduction;
    /** 최종 환산 점수 */
    private double finalScore;
    /** 종합 등급 (A, B, C, D) */
    private String grade; // A, B, C, D
}
