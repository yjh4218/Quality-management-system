package com.example.ims.dto;

import com.example.ims.entity.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * [기능 정의] NCR(부적합품 보고서) 상세 조회 응답 DTO
 * [사용 위치] NonConformanceController 및 NCR 상세 드로어·그리드
 * [주의사항] from()에서 하위 조치과제 목록 변환 및 각 Enum 한글 설명을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NonConformanceReportResponse {

    private Long id;
    private Long version;
    private String ncrNumber;
    private String title;
    private NcrOccurrenceStage stage;
    private String stageDescription;
    private NcrSeverity severity;
    private String severityDescription;
    private NcrStatus status;
    private String statusDescription;
    private String sourceType;
    private Long sourceRecordId;
    private String itemCode;
    private String productName;
    private String lotNumber;
    private BigDecimal affectedQuantity;
    private String unit;
    private String supplierName;
    private LocalDate occurredDate;
    private String discoveredBy;
    private String defectType;
    private String defectDescription;
    private String immediateAction;
    private QuarantineStatus quarantineStatus;
    private String quarantineStatusDescription;
    private String quarantineLocation;
    private String rootCauseAnalysis;
    private NcrDispositionType dispositionType;
    private String dispositionTypeDescription;
    private String dispositionDetails;
    private String dispositionApprovedBy;
    private LocalDateTime dispositionApprovedAt;
    private String reworkInstructions;
    private String concessionJustification;
    private Boolean capaRequired;
    private CapaLinkageStatus capaStatus;
    private String capaStatusDescription;
    private String capaReferenceId;
    private String capaRationale;
    private String closedBy;
    private LocalDateTime closedAt;
    private String closureRemarks;
    private List<NcrActionItemResponse> actionItems;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

    /**
     * NonConformanceReport 엔티티를 상세 응답 DTO로 변환합니다.
     * @param entity 부적합품 보고서 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static NonConformanceReportResponse from(NonConformanceReport entity) {
        if (entity == null) return null;
        // 1. 하위 조치과제 목록을 응답 DTO로 변환
        List<NcrActionItemResponse> actions = entity.getActionItems() != null
                ? entity.getActionItems().stream().map(NcrActionItemResponse::from).collect(Collectors.toList())
                : Collections.emptyList();

        // 2. NCR 기본 정보, 격리/원인/처리/CAPA/종결 정보 및 Enum 설명 매핑
        return NonConformanceReportResponse.builder()
                .id(entity.getId())
                .version(entity.getVersion())
                .ncrNumber(entity.getNcrNumber())
                .title(entity.getTitle())
                .stage(entity.getStage())
                .stageDescription(entity.getStage() != null ? entity.getStage().getDescription() : null)
                .severity(entity.getSeverity())
                .severityDescription(entity.getSeverity() != null ? entity.getSeverity().getDescription() : null)
                .status(entity.getStatus())
                .statusDescription(entity.getStatus() != null ? entity.getStatus().getDescription() : null)
                .sourceType(entity.getSourceType())
                .sourceRecordId(entity.getSourceRecordId())
                .itemCode(entity.getItemCode())
                .productName(entity.getProductName())
                .lotNumber(entity.getLotNumber())
                .affectedQuantity(entity.getAffectedQuantity())
                .unit(entity.getUnit())
                .supplierName(entity.getSupplierName())
                .occurredDate(entity.getOccurredDate())
                .discoveredBy(entity.getDiscoveredBy())
                .defectType(entity.getDefectType())
                .defectDescription(entity.getDefectDescription())
                .immediateAction(entity.getImmediateAction())
                .quarantineStatus(entity.getQuarantineStatus())
                .quarantineStatusDescription(entity.getQuarantineStatus() != null ? entity.getQuarantineStatus().getDescription() : null)
                .quarantineLocation(entity.getQuarantineLocation())
                .rootCauseAnalysis(entity.getRootCauseAnalysis())
                .dispositionType(entity.getDispositionType())
                .dispositionTypeDescription(entity.getDispositionType() != null ? entity.getDispositionType().getDescription() : null)
                .dispositionDetails(entity.getDispositionDetails())
                .dispositionApprovedBy(entity.getDispositionApprovedBy())
                .dispositionApprovedAt(entity.getDispositionApprovedAt())
                .reworkInstructions(entity.getReworkInstructions())
                .concessionJustification(entity.getConcessionJustification())
                .capaRequired(entity.getCapaRequired())
                .capaStatus(entity.getCapaStatus())
                .capaStatusDescription(entity.getCapaStatus() != null ? entity.getCapaStatus().getDescription() : null)
                .capaReferenceId(entity.getCapaReferenceId())
                .capaRationale(entity.getCapaRationale())
                .closedBy(entity.getClosedBy())
                .closedAt(entity.getClosedAt())
                .closureRemarks(entity.getClosureRemarks())
                .actionItems(actions)
                .createdAt(entity.getCreatedAt())
                .createdBy(entity.getCreatedBy())
                .updatedAt(entity.getUpdatedAt())
                .updatedBy(entity.getUpdatedBy())
                .build();
    }
}
