package com.example.ims.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] 고객 불만·안전성 평가 원인조사 결과 등록 요청 DTO
 * [사용 위치] ComplaintSafetyController 및 불만 안전성 평가 원인조사 모달
 * [주의사항] investigationRequired=false인 경우 noInvestigationReason(미실시 사유) 기록 권장
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintInvestigationRequest {

    /** 원인조사 실시 여부 (필수) */
    @NotNull(message = "원인조사 실시 여부는 필수입니다.")
    private Boolean investigationRequired;

    /** 원인조사 미실시 사유 */
    private String noInvestigationReason;
    /** 원인조사 결과 요약 */
    private String investigationSummary;

    /** CAPA 연계 필요 여부 */
    private Boolean capaRequired;
    /** CAPA 연계/미연계 근거 */
    private String capaRationale;
    /** 연계된 CAPA 관리번호 */
    private String capaNumber;
}
