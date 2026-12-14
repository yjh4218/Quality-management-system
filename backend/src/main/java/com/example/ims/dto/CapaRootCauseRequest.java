package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * [기능 정의] CAPA 근본원인 분석(5-Why 및 Fishbone 6M) 등록/수정 요청 DTO
 * [사용 위치] CapaController 및 CAPA 근본원인 분석 탭
 * [주의사항] rootCauseAnalysis 종합 분석은 필수이며 5-Why/6M 세부 항목은 선택 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CapaRootCauseRequest {

    /** 근본원인 종합 분석 내용 (필수) */
    @NotBlank(message = "근본원인 종합 분석 내용은 필수입니다.")
    private String rootCauseAnalysis;

    // 5-Why
    /** 5-Why 1단계 원인 */
    private String why1;
    /** 5-Why 2단계 원인 */
    private String why2;
    /** 5-Why 3단계 원인 */
    private String why3;
    /** 5-Why 4단계 원인 */
    private String why4;
    /** 5-Why 5단계 근본원인 */
    private String why5;

    // Fishbone 6M
    /** Fishbone 6M - 인적 요인(Man) */
    private String fishboneMan;
    /** Fishbone 6M - 설비 요인(Machine) */
    private String fishboneMachine;
    /** Fishbone 6M - 자재 요인(Material) */
    private String fishboneMaterial;
    /** Fishbone 6M - 방법 요인(Method) */
    private String fishboneMethod;
    /** Fishbone 6M - 측정 요인(Measurement) */
    private String fishboneMeasurement;
    /** Fishbone 6M - 환경 요인(Environment) */
    private String fishboneEnvironment;
}
