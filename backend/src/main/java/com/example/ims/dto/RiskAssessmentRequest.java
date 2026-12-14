package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] ISO 14971 위험성 평가 파일(RMF) 등록 및 수정 요청 DTO
 * [사용 위치] RiskManagementController (/api/eqms/risk-assessments) 및 위험관리 등록 모달
 * [주의사항] title, productName, riskPhase, author, assessmentDate는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RiskAssessmentRequest {

    /** 위험성 평가 번호 (미입력 시 자동 채번) */
    private String assessmentNo;

    /** 평가 문서 제목 (필수) */
    @NotBlank(message = "평가 제목은 필수입니다.")
    private String title;

    /** 연계 품목 ID */
    private Long productId;

    /** 연계 품목 코드 */
    private String productCode;

    /** 대상 품목/의료기기명 (필수) */
    @NotBlank(message = "대상 품목명은 필수입니다.")
    private String productName;

    /** 제품군 구분 (MEDICAL_DEVICE, IVD, COMBINATION, COSMETICS_DEVICE) */
    private String targetFamily; // MEDICAL_DEVICE, IVD, COMBINATION, COSMETICS_DEVICE

    /** 위험관리 단계 (DESIGN, PROCESS, USE, POST_MARKET, 필수) */
    @NotBlank(message = "위험관리 단계는 필수입니다.")
    private String riskPhase; // DESIGN, PROCESS, USE, POST_MARKET

    /** 버전 태그 (1.0, 1.1 등) */
    private String versionTag; // 1.0, 1.1, etc.

    /** 문서 상태 (DRAFT, REVIEW, APPROVED, OBSOLETE) */
    private String status; // DRAFT, REVIEW, APPROVED, OBSOLETE

    /** 작성자 성명 (필수) */
    @NotBlank(message = "작성자는 필수입니다.")
    private String author;

    /** 검토자 성명 */
    private String reviewer;

    /** 승인자 성명 */
    private String approver;

    /** 평가 기준 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "평가 기준일자는 필수입니다.")
    private LocalDate assessmentDate;

    /** 승인 일자 (YYYY-MM-DD) */
    private LocalDate approvalDate;

    /** 평가 적용 범위 설명 */
    private String scopeDescription;

    /** 종합 잔여위험 수용 가능 여부 */
    private Boolean overallResidualRiskAcceptable;

    /** 종합 위험평가 결론 */
    private String overallConclusion;
}
