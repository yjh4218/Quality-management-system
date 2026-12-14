package com.example.ims.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] ISO 14971 위해요인(Hazard) 및 FMEA 통제 조치·잔여위험 평가 항목 요청 DTO
 * [사용 위치] RiskManagementController 및 위험요인 등록/수정 모달
 * [주의사항] 심각도(Severity)와 발생확률(Probability)은 모두 1~5 정수 범위 검증 적용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RiskHazardItemRequest {

    /** 위해요인 항목 번호 (예: HAZ-001) */
    private String itemNo;

    /** 위험 분류 (BIO_SAFETY, ELECTRICAL, SOFTWARE, MECHANICAL 등, 필수) */
    @NotBlank(message = "위험 분류는 필수입니다.")
    private String category; // BIO_SAFETY, ELECTRICAL, SOFTWARE, MECHANICAL, USABILITY, RAW_MATERIAL, ENVIRONMENTAL

    /** 1단계 위해요인(Hazard, 필수) */
    @NotBlank(message = "위해요인(Hazard)은 필수입니다.")
    private String hazard;

    /** 2단계 위해상황(Hazardous Situation, 필수) */
    @NotBlank(message = "위해상황(Hazardous Situation)은 필수입니다.")
    private String hazardousSituation;

    /** 3단계 피해(Harm, 필수) */
    @NotBlank(message = "피해(Harm)는 필수입니다.")
    private String harm;

    /** 통제 전 초기 심각도 (1~5, 필수) */
    @NotNull(message = "초기 심각도는 필수입니다.")
    @Min(1) @Max(5)
    private Integer initialSeverity;

    /** 통제 전 초기 발생확률 (1~5, 필수) */
    @NotNull(message = "초기 발생확률은 필수입니다.")
    @Min(1) @Max(5)
    private Integer initialProbability;

    /** 위험 통제 수단 유형 (INHERENT_SAFETY, PROTECTIVE_MEASURES, INFORMATION_FOR_SAFETY, 필수) */
    @NotBlank(message = "통제 조치 유형은 필수입니다.")
    private String controlCategory; // INHERENT_SAFETY, PROTECTIVE_MEASURES, INFORMATION_FOR_SAFETY

    /** 위험 통제 조치 상세 내용 (필수) */
    @NotBlank(message = "위험 통제 조치 내용은 필수입니다.")
    private String controlMeasures;

    /** 통제 조치 진행 상태 (PENDING, IN_PROGRESS, COMPLETED, VERIFIED) */
    private String controlStatus; // PENDING, IN_PROGRESS, COMPLETED, VERIFIED

    /** 통제 효과성 검증 방법 */
    private String verificationMethod;

    /** 검증 결과 (PASS, CONDITIONAL, FAIL) */
    private String verificationResult; // PASS, CONDITIONAL, FAIL

    /** 통제 후 잔여 심각도 (1~5, 필수) */
    @NotNull(message = "잔여 심각도는 필수입니다.")
    @Min(1) @Max(5)
    private Integer residualSeverity;

    /** 통제 후 잔여 발생확률 (1~5, 필수) */
    @NotNull(message = "잔여 발생확률은 필수입니다.")
    @Min(1) @Max(5)
    private Integer residualProbability;

    /** 유익성-위험성(Benefit-Risk) 분석 필요 여부 */
    private Boolean benefitRiskNeeded;

    /** 유익성-위험성 분석 요약 */
    private String benefitRiskSummary;

    /** 비고 */
    private String remarks;
}
