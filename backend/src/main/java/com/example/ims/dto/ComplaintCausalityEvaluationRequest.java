package com.example.ims.dto;

import com.example.ims.entity.CausalityGrade;
import com.example.ims.entity.ReportabilityStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 고객 불만·이상사례 인과관계 평가 및 중대성·보고대상 판정 요청 DTO
 * [사용 위치] ComplaintSafetyController 및 불만 안전성 평가 인과관계 평가 모달
 * [주의사항] causalityGrade와 causalityRationale는 필수 입력이며 중대 사례 시 reportDeadline 설정
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintCausalityEvaluationRequest {

    /** 인과관계 평가 등급 (WHO-UMC/Naranjo 등, 필수) */
    @NotNull(message = "인과관계 평가 등급은 필수입니다.")
    private CausalityGrade causalityGrade;

    /** 인과관계 판단 근거 (필수) */
    @NotBlank(message = "인과관계 판단 근거는 필수입니다.")
    private String causalityRationale;

    /** 중대한 유해사례(Serious AE) 여부 */
    private Boolean isSerious;
    /** 중대성 판정 사유 */
    private String seriousReason;

    /** 규제기관 보고 대상 여부 상태 */
    private ReportabilityStatus reportabilityStatus;
    /** 법정 보고 기한일 (YYYY-MM-DD) */
    private LocalDate reportDeadline;

    /** CAPA 연계 필요 여부 */
    private Boolean capaRequired;
    /** CAPA 연계/미연계 판단 근거 */
    private String capaRationale;
}
