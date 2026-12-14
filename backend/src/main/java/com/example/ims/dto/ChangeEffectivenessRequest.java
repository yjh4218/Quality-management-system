package com.example.ims.dto;

import com.example.ims.entity.EffectivenessStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 변경관리 효과성 검증 평가 제출 요청 DTO
 * [사용 위치] ChangeControlController 및 변경관리 효과성 검증 탭
 * [주의사항] 평가일자, 판정 상태, 평가 요약, 평가자 성명 모두 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChangeEffectivenessRequest {

    /** 효과성 평가 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "효과성 평가 일자는 필수입니다.")
    private LocalDate effectivenessEvalDate;

    /** 효과성 판정 상태 (필수) */
    @NotNull(message = "효과성 판정 상태는 필수입니다.")
    private EffectivenessStatus effectivenessStatus;

    /** 효과성 평가 요약 (필수) */
    @NotBlank(message = "효과성 평가 요약은 필수입니다.")
    private String effectivenessSummary;

    /** 평가자 성명 (필수) */
    @NotBlank(message = "평가자 성명은 필수입니다.")
    private String evaluatorName;
}
