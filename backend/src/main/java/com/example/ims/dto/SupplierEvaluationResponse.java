package com.example.ims.dto;

import com.example.ims.entity.EvaluationPeriod;
import com.example.ims.entity.SupplierEvaluation;
import com.example.ims.entity.SupplierGrade;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 공급업체 정기 종합평가 조회 응답 DTO
 * [사용 위치] SupplierManagementController 및 공급업체 평가 이력 그리드
 * [주의사항] fromEntity()에서 연관 SupplierQualification 및 Manufacturer 이름을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupplierEvaluationResponse {

    /** 평가 레코드 ID */
    private Long id;
    /** 공급업체 적격성 ID */
    private Long qualificationId;
    /** 공급업체 코드 */
    private String supplierCode;
    /** 제조사/공급업체명 */
    private String manufacturerName;
    /** 평가 연도 */
    private Integer evaluationYear;
    /** 평가 주기 열거형 */
    private EvaluationPeriod evaluationPeriod;
    /** 평가 주기 한글 설명 */
    private String evaluationPeriodDesc;
    /** 품질 점수 (0~40) */
    private Integer qualityScore;
    /** 납기 점수 (0~25) */
    private Integer deliveryScore;
    /** 규제/서류 점수 (0~20) */
    private Integer complianceScore;
    /** 서비스/협력 점수 (0~15) */
    private Integer serviceScore;
    /** 종합 합계 점수 (0~100) */
    private Integer totalScore;
    /** 산출 등급 열거형 */
    private SupplierGrade evaluationGrade;
    /** 산출 등급 한글 설명 */
    private String evaluationGradeDesc;
    /** 평가 일자 (YYYY-MM-DD) */
    private LocalDate evaluationDate;
    /** 평가자 성명 */
    private String evaluatorName;
    /** 평가자 부서 */
    private String evaluatorDepartment;
    /** 평가 요약 */
    private String evaluationSummary;
    /** 시정조치 필요 여부 */
    private Boolean correctiveActionRequired;
    /** 시정조치 상세 */
    private String actionDetails;
    /** 연계 CAPA ID */
    private Long capaId;
    /** 생성자 아이디 */
    private String createdBy;
    /** 수정자 아이디 */
    private String updatedBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;

    /**
     * SupplierEvaluation 엔티티를 응답 DTO로 변환합니다.
     * @param entity 공급업체 평가 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static SupplierEvaluationResponse fromEntity(SupplierEvaluation entity) {
        if (entity == null) return null;
        // 1. 연관 적격성 마스터 및 제조사명 null-safe 추출
        String supplierCode = null;
        String mfrName = null;
        if (entity.getQualification() != null) {
            supplierCode = entity.getQualification().getSupplierCode();
            if (entity.getQualification().getManufacturer() != null) {
                mfrName = entity.getQualification().getManufacturer().getName();
            }
        }
        // 2. 점수, 등급 설명 및 감사추적 필드 매핑
        return SupplierEvaluationResponse.builder()
                .id(entity.getId())
                .qualificationId(entity.getQualification() != null ? entity.getQualification().getId() : null)
                .supplierCode(supplierCode)
                .manufacturerName(mfrName)
                .evaluationYear(entity.getEvaluationYear())
                .evaluationPeriod(entity.getEvaluationPeriod())
                .evaluationPeriodDesc(entity.getEvaluationPeriod() != null ? entity.getEvaluationPeriod().getDescription() : null)
                .qualityScore(entity.getQualityScore())
                .deliveryScore(entity.getDeliveryScore())
                .complianceScore(entity.getComplianceScore())
                .serviceScore(entity.getServiceScore())
                .totalScore(entity.getTotalScore())
                .evaluationGrade(entity.getEvaluationGrade())
                .evaluationGradeDesc(entity.getEvaluationGrade() != null ? entity.getEvaluationGrade().getDescription() : null)
                .evaluationDate(entity.getEvaluationDate())
                .evaluatorName(entity.getEvaluatorName())
                .evaluatorDepartment(entity.getEvaluatorDepartment())
                .evaluationSummary(entity.getEvaluationSummary())
                .correctiveActionRequired(entity.getCorrectiveActionRequired())
                .actionDetails(entity.getActionDetails())
                .capaId(entity.getCapaId())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
