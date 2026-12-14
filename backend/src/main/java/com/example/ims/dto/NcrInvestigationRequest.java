package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * [기능 정의] NCR 부적합 원인조사 결과 및 CAPA 연계 여부 등록 요청 DTO
 * [사용 위치] NonConformanceController 및 NCR 원인조사 모달
 * [주의사항] rootCauseAnalysis(근본 원인 분석 내용)는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrInvestigationRequest {

    /** 근본 원인 분석 내용 (필수) */
    @NotBlank(message = "근본 원인 분석 내용은 필수입니다.")
    private String rootCauseAnalysis;

    /** CAPA 연계 필요 여부 */
    private Boolean capaRequired;
    /** CAPA 연계 판단 근거 */
    private String capaRationale;
}
