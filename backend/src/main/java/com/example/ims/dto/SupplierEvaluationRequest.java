package com.example.ims.dto;

import com.example.ims.entity.EvaluationPeriod;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 공급업체 정기 종합평가(품질 40 + 납기 25 + 규제 20 + 서비스 15 = 100점) 등록·수정 요청 DTO
 * [사용 위치] SupplierManagementController (/api/eqms/suppliers/evaluations) 및 공급업체 평가 모달
 * [주의사항] 각 항목별 배점 상한(40/25/20/15) @Min/@Max 검증 적용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupplierEvaluationRequest {

    /** 대상 공급업체 적격성 ID (필수) */
    @NotNull(message = "공급업체 자격 ID는 필수입니다.")
    private Long qualificationId;

    /** 평가 연도 (필수) */
    @NotNull(message = "평가 연도는 필수입니다.")
    private Integer evaluationYear;

    /** 평가 주기 구분 (기본값: ANNUAL) */
    @Builder.Default
    private EvaluationPeriod evaluationPeriod = EvaluationPeriod.ANNUAL;

    /** 품질 점수 (0~40점, 필수) */
    @NotNull(message = "품질 점수는 필수입니다.")
    @Min(value = 0, message = "품질 점수는 0점 이상이어야 합니다.")
    @Max(value = 40, message = "품질 점수는 40점 이하여야 합니다.")
    private Integer qualityScore;

    /** 납기 점수 (0~25점, 필수) */
    @NotNull(message = "납기 점수는 필수입니다.")
    @Min(value = 0, message = "납기 점수는 0점 이상이어야 합니다.")
    @Max(value = 25, message = "납기 점수는 25점 이하여야 합니다.")
    private Integer deliveryScore;

    /** 규제/서류 적합성 점수 (0~20점, 필수) */
    @NotNull(message = "규제/서류 적합성 점수는 필수입니다.")
    @Min(value = 0, message = "규제/서류 적합성 점수는 0점 이상이어야 합니다.")
    @Max(value = 20, message = "규제/서류 적합성 점수는 20점 이하여야 합니다.")
    private Integer complianceScore;

    /** 서비스/협력 점수 (0~15점, 필수) */
    @NotNull(message = "서비스/협력 점수는 필수입니다.")
    @Min(value = 0, message = "서비스/협력 점수는 0점 이상이어야 합니다.")
    @Max(value = 15, message = "서비스/협력 점수는 15점 이하여야 합니다.")
    private Integer serviceScore;

    /** 평가 수행 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "평가 일자는 필수입니다.")
    private LocalDate evaluationDate;

    /** 평가자 성명 (필수) */
    @NotBlank(message = "평가자 성명은 필수입니다.")
    private String evaluatorName;

    /** 평가자 소속 부서 */
    private String evaluatorDepartment;
    /** 종합 평가 의견 */
    private String evaluationSummary;

    /** 시정조치(CAPA) 요구 여부 (기본값: false) */
    @Builder.Default
    private Boolean correctiveActionRequired = false;

    /** 요구되는 시정조치 상세 */
    private String actionDetails;
    /** 연계 CAPA ID */
    private Long capaId;
}
