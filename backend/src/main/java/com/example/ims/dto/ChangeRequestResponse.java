package com.example.ims.dto;

import com.example.ims.entity.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * [기능 정의] 변경요청서(CR) 상세 조회 응답 DTO
 * [사용 위치] ChangeControlController 및 변경관리 상세 드로어·그리드
 * [주의사항] fromEntity()에서 삭제되지 않은 조치항목만 필터링해 진행률(actionProgressPercent)을 계산
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChangeRequestResponse {

    private Long id;
    private Long version;
    private String changeNumber;
    private String title;
    private ChangeCategory category;
    private String categoryDescription;
    private ChangeUrgency urgency;
    private String urgencyDescription;
    private ChangeStatus status;
    private String statusDescription;

    private String targetItemName;
    private String itemCode;
    private String initiatorName;
    private String department;
    private LocalDate requestDate;
    private LocalDate targetCompletionDate;
    private LocalDate actualCompletionDate;

    private String changeReason;
    private String currentState;
    private String proposedChange;

    // 영향평가
    private Boolean regulatoryImpact;
    private String regulatoryDetails;
    private Boolean qualitySafetyImpact;
    private String qualityDetails;
    private Boolean validationRequired;
    private String validationDetails;

    // 양방향 추적성 연계
    private Long riskAssessmentId;
    private String riskAssessmentCode;
    private Long dmsDocumentId;
    private String dmsDocumentNumber;
    private Long designProjectId;
    private String designProjectCode;

    // CCB 심의
    private LocalDate ccbReviewDate;
    private String ccbAttendees;
    private String ccbSummary;
    private CcbDecision ccbDecision;
    private String ccbDecisionDescription;
    private String ccbConditions;

    // 효과성 검증
    private Boolean effectivenessRequired;
    private LocalDate effectivenessDueDate;
    private LocalDate effectivenessEvalDate;
    private EffectivenessStatus effectivenessStatus;
    private String effectivenessStatusDescription;
    private String effectivenessSummary;
    private String evaluatorName;

    // 조치 항목 집계
    private Integer totalActionItemsCount;
    private Integer completedActionItemsCount;
    private Double actionProgressPercent;

    @Builder.Default
    private List<ChangeActionItemResponse> actionItems = new ArrayList<>();

    // 감사추적
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String createdBy;
    private String updatedBy;

    /**
     * ChangeRequest 엔티티를 상세 응답 DTO로 변환합니다.
     * @param entity 변경요청서 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static ChangeRequestResponse fromEntity(ChangeRequest entity) {
        if (entity == null) return null;

        // 1. 소프트 삭제되지 않은 실행 조치항목 필터링 및 DTO 변환
        List<ChangeActionItemResponse> items = entity.getActionItems() != null ?
                entity.getActionItems().stream()
                        .filter(i -> !Boolean.TRUE.equals(i.getIsDeleted()))
                        .map(ChangeActionItemResponse::fromEntity)
                        .collect(Collectors.toList()) : new ArrayList<>();

        // 2. 조치항목 완료 건수 및 백분율 진행률(소수 첫째 자리 반올림) 계산
        int totalItems = items.size();
        long completed = items.stream().filter(i -> "COMPLETED".equalsIgnoreCase(i.getStatus())).count();
        double progress = totalItems > 0 ? Math.round((completed * 100.0 / totalItems) * 10.0) / 10.0 : 0.0;

        // 3. 기본 정보, 영향평가, CCB 심의, 효과성 검증, 감사추적 필드 매핑
        return ChangeRequestResponse.builder()
                .id(entity.getId())
                .version(entity.getVersion())
                .changeNumber(entity.getChangeNumber())
                .title(entity.getTitle())
                .category(entity.getCategory())
                .categoryDescription(entity.getCategory() != null ? entity.getCategory().getDescription() : "")
                .urgency(entity.getUrgency())
                .urgencyDescription(entity.getUrgency() != null ? entity.getUrgency().getDescription() : "")
                .status(entity.getStatus())
                .statusDescription(entity.getStatus() != null ? entity.getStatus().getDescription() : "")
                .targetItemName(entity.getTargetItemName())
                .itemCode(entity.getItemCode())
                .initiatorName(entity.getInitiatorName())
                .department(entity.getDepartment())
                .requestDate(entity.getRequestDate())
                .targetCompletionDate(entity.getTargetCompletionDate())
                .actualCompletionDate(entity.getActualCompletionDate())
                .changeReason(entity.getChangeReason())
                .currentState(entity.getCurrentState())
                .proposedChange(entity.getProposedChange())
                .regulatoryImpact(entity.getRegulatoryImpact())
                .regulatoryDetails(entity.getRegulatoryDetails())
                .qualitySafetyImpact(entity.getQualitySafetyImpact())
                .qualityDetails(entity.getQualityDetails())
                .validationRequired(entity.getValidationRequired())
                .validationDetails(entity.getValidationDetails())
                .riskAssessmentId(entity.getRiskAssessmentId())
                .riskAssessmentCode(entity.getRiskAssessmentCode())
                .dmsDocumentId(entity.getDmsDocumentId())
                .dmsDocumentNumber(entity.getDmsDocumentNumber())
                .designProjectId(entity.getDesignProjectId())
                .designProjectCode(entity.getDesignProjectCode())
                .ccbReviewDate(entity.getCcbReviewDate())
                .ccbAttendees(entity.getCcbAttendees())
                .ccbSummary(entity.getCcbSummary())
                .ccbDecision(entity.getCcbDecision())
                .ccbDecisionDescription(entity.getCcbDecision() != null ? entity.getCcbDecision().getDescription() : "")
                .ccbConditions(entity.getCcbConditions())
                .effectivenessRequired(entity.getEffectivenessRequired())
                .effectivenessDueDate(entity.getEffectivenessDueDate())
                .effectivenessEvalDate(entity.getEffectivenessEvalDate())
                .effectivenessStatus(entity.getEffectivenessStatus())
                .effectivenessStatusDescription(entity.getEffectivenessStatus() != null ? entity.getEffectivenessStatus().getDescription() : "")
                .effectivenessSummary(entity.getEffectivenessSummary())
                .evaluatorName(entity.getEvaluatorName())
                .totalActionItemsCount(totalItems)
                .completedActionItemsCount((int) completed)
                .actionProgressPercent(progress)
                .actionItems(items)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .build();
    }
}
