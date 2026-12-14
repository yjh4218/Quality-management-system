package com.example.ims.dto;

import com.example.ims.entity.AuthorityType;
import com.example.ims.entity.IncidentSeverity;
import com.example.ims.entity.ProductRegulatoryType;
import com.example.ims.entity.VigilanceReport;
import com.example.ims.entity.VigilanceReportClassification;
import com.example.ims.entity.VigilanceSourceType;
import com.example.ims.entity.VigilanceSubmissionStatus;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * [기능 정의] 규제당국 이상사례/부작용 보고(Vigilance / MDR) 조회 응답 DTO
 * [사용 위치] VigilanceRecallController 및 이상사례 보고 목록·상세 화면
 * [주의사항] fromEntity()에서 오늘 날짜 기준 법정 마감일 잔여 일수(daysRemaining) 및 지연(isOverdue) 산출
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VigilanceReportResponse {

    private Long id;
    private String reportNumber;
    private String title;
    private AuthorityType authorityType;
    private String authorityTypeName;
    private ProductRegulatoryType regulatoryType;
    private String regulatoryTypeName;
    private VigilanceReportClassification reportClassification;
    private String reportClassificationDescription;
    private IncidentSeverity incidentSeverity;
    private String incidentSeverityDescription;
    private VigilanceSourceType sourceType;
    private String sourceTypeName;
    private Long sourceId;
    private String sourceNumber;
    private String sourceDescription;

    private String itemCode;
    private String productName;
    private String lotNumber;
    private Boolean isLotUnknown;

    private LocalDate awarenessDate;
    private LocalDate dueDate;
    private LocalDate submissionDate;
    private VigilanceSubmissionStatus submissionStatus;
    private String submissionStatusName;
    private String authoritySubmissionNumber;

    // D-Day 계산 (제출 전인 경우 마감일까지 남은 일수, 마감 초과 시 음수)
    private Long daysRemaining;
    private Boolean isOverdue;

    private String incidentDescription;
    private String patientImpact;
    private String preliminaryCausality;
    private String reporterName;
    private String reportedToDepartment;
    private String actionTaken;

    private Boolean capaRequired;
    private Long capaId;
    private String capaNumber;

    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * VigilanceReport 엔티티를 응답 DTO로 변환하고 법정 기한 잔여 일수(D-Day)를 계산합니다.
     * @param entity 이상사례 보고 엔티티
     * @return 변환된 응답 DTO
     */
    public static VigilanceReportResponse fromEntity(VigilanceReport entity) {
        // 1. 오늘 날짜 기준으로 마감일까지의 잔여 일수 및 미제출 지연 여부 산출
        LocalDate today = LocalDate.now();
        Long daysRemaining = null;
        boolean isOverdue = false;

        if (entity.getDueDate() != null) {
            daysRemaining = ChronoUnit.DAYS.between(today, entity.getDueDate());
            if (entity.getSubmissionStatus() == VigilanceSubmissionStatus.DRAFT && daysRemaining < 0) {
                isOverdue = true;
            }
        }

        // 2. 보고서 기본 정보 및 Enum 설명·D-Day 지표 매핑
        return VigilanceReportResponse.builder()
                .id(entity.getId())
                .reportNumber(entity.getReportNumber())
                .title(entity.getTitle())
                .authorityType(entity.getAuthorityType())
                .authorityTypeName(entity.getAuthorityType() != null ? entity.getAuthorityType().name() : null)
                .regulatoryType(entity.getRegulatoryType())
                .regulatoryTypeName(entity.getRegulatoryType() != null ? entity.getRegulatoryType().getDescription() : null)
                .reportClassification(entity.getReportClassification())
                .reportClassificationDescription(entity.getReportClassification() != null ? entity.getReportClassification().getDescription() : null)
                .incidentSeverity(entity.getIncidentSeverity())
                .incidentSeverityDescription(entity.getIncidentSeverity() != null ? entity.getIncidentSeverity().getDescription() : null)
                .sourceType(entity.getSourceType())
                .sourceTypeName(entity.getSourceType() != null ? entity.getSourceType().name() : null)
                .sourceId(entity.getSourceId())
                .sourceNumber(entity.getSourceNumber())
                .sourceDescription(entity.getSourceDescription())
                .itemCode(entity.getItemCode())
                .productName(entity.getProductName())
                .lotNumber(entity.getLotNumber())
                .isLotUnknown(entity.getIsLotUnknown())
                .awarenessDate(entity.getAwarenessDate())
                .dueDate(entity.getDueDate())
                .submissionDate(entity.getSubmissionDate())
                .submissionStatus(entity.getSubmissionStatus())
                .submissionStatusName(entity.getSubmissionStatus() != null ? entity.getSubmissionStatus().getDescription() : null)
                .authoritySubmissionNumber(entity.getAuthoritySubmissionNumber())
                .daysRemaining(daysRemaining)
                .isOverdue(isOverdue)
                .incidentDescription(entity.getIncidentDescription())
                .patientImpact(entity.getPatientImpact())
                .preliminaryCausality(entity.getPreliminaryCausality())
                .reporterName(entity.getReporterName())
                .reportedToDepartment(entity.getReportedToDepartment())
                .actionTaken(entity.getActionTaken())
                .capaRequired(entity.getCapaRequired())
                .capaId(entity.getCapaId())
                .capaNumber(entity.getCapaNumber())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
