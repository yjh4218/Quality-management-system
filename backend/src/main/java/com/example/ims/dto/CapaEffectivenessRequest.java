package com.example.ims.dto;

import com.example.ims.entity.EffectivenessResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] CAPA 효과성 검증 평가 제출 요청 DTO
 * [사용 위치] CapaController 및 CAPA 효과성 검증 모달
 * [주의사항] effectivenessResult 및 객관적 입증 데이터(effectivenessEvidence) 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CapaEffectivenessRequest {

    /** 효과성 평가 판정 결과 (필수) */
    @NotNull(message = "효과성 평가 결과는 필수입니다.")
    private EffectivenessResult effectivenessResult;

    /** 효과성 객관적 입증 증거/데이터 (필수) */
    @NotBlank(message = "효과성 객관적 입증 증거/데이터는 필수입니다.")
    private String effectivenessEvidence;

    /** 부적합 시 후속 조치 필요 여부 */
    private Boolean followUpActionRequired;
}
