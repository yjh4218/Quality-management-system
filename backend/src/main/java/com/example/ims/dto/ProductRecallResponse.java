package com.example.ims.dto;

import com.example.ims.entity.AuthorityType;
import com.example.ims.entity.ProductRecall;
import com.example.ims.entity.ProductRegulatoryType;
import com.example.ims.entity.RecallClass;
import com.example.ims.entity.RecallStatus;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 제품 회수(Product Recall) 및 수량 대사(Reconciliation) 조회 응답 DTO
 * [사용 위치] VigilanceRecallController 및 제품 회수 상세 화면·그리드
 * [주의사항] fromEntity()에서 출고 수량 대비 파악 수량 합계(accountedQuantity) 및 차이(discrepancyQuantity) 산출
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductRecallResponse {

    private Long id;
    private String recallNumber;
    private String title;
    private RecallClass recallClass;
    private String recallClassName;
    private AuthorityType authorityType;
    private String authorityTypeName;
    private ProductRegulatoryType regulatoryType;
    private String regulatoryTypeName;
    private RecallStatus status;
    private String statusName;

    private String itemCode;
    private String productName;
    private String lotNumber;
    private LocalDate distributionStartDate;
    private LocalDate distributionEndDate;

    private LocalDate initiationDate;
    private LocalDate authorityReportDate;
    private String authorityApprovalNumber;
    private String recallReason;
    private String healthHazardAssessment;

    // 수량 대사 (Reconciliation)
    private Integer shippedQuantity;
    private Integer recalledQuantity;
    private Integer quarantinedQuantity;
    private Integer disposedQuantity;
    private Integer unretrievedQuantity;
    private Integer accountedQuantity;
    private Integer discrepancyQuantity;
    private Double recoveryRate;
    private Boolean isReconciliationBalanced;

    private String disposalMethod;
    private LocalDate disposalDate;
    private String disposalWitness;

    private String assignedLeader;
    private Long capaId;
    private String capaNumber;
    private String closureSummary;
    private LocalDate closedDate;
    private String closedBy;

    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * ProductRecall 엔티티를 응답 DTO로 변환하고 수량 대사 지표를 계산합니다.
     * @param entity 제품 회수 엔티티
     * @return 변환된 응답 DTO
     */
    public static ProductRecallResponse fromEntity(ProductRecall entity) {
        // 1. 출고·회수·격리·폐기·미회수 수량 null-safe 추출
        int shipped = entity.getShippedQuantity() != null ? entity.getShippedQuantity() : 0;
        int recalled = entity.getRecalledQuantity() != null ? entity.getRecalledQuantity() : 0;
        int quarantined = entity.getQuarantinedQuantity() != null ? entity.getQuarantinedQuantity() : 0;
        int disposed = entity.getDisposedQuantity() != null ? entity.getDisposedQuantity() : 0;
        int unretrieved = entity.getUnretrievedQuantity() != null ? entity.getUnretrievedQuantity() : 0;

        // 2. 파악 총 수량, 차이 수량 및 수량 대사 일치 여부 산출
        int accounted = recalled + quarantined + disposed + unretrieved;
        int discrepancy = shipped - accounted;
        boolean balanced = (shipped > 0 && discrepancy == 0);

        // 3. 기본 정보, Enum 설명 및 대사 결과 매핑
        return ProductRecallResponse.builder()
                .id(entity.getId())
                .recallNumber(entity.getRecallNumber())
                .title(entity.getTitle())
                .recallClass(entity.getRecallClass())
                .recallClassName(entity.getRecallClass() != null ? entity.getRecallClass().getDescription() : null)
                .authorityType(entity.getAuthorityType())
                .authorityTypeName(entity.getAuthorityType() != null ? entity.getAuthorityType().name() : null)
                .regulatoryType(entity.getRegulatoryType())
                .regulatoryTypeName(entity.getRegulatoryType() != null ? entity.getRegulatoryType().getDescription() : null)
                .status(entity.getStatus())
                .statusName(entity.getStatus() != null ? entity.getStatus().getDescription() : null)
                .itemCode(entity.getItemCode())
                .productName(entity.getProductName())
                .lotNumber(entity.getLotNumber())
                .distributionStartDate(entity.getDistributionStartDate())
                .distributionEndDate(entity.getDistributionEndDate())
                .initiationDate(entity.getInitiationDate())
                .authorityReportDate(entity.getAuthorityReportDate())
                .authorityApprovalNumber(entity.getAuthorityApprovalNumber())
                .recallReason(entity.getRecallReason())
                .healthHazardAssessment(entity.getHealthHazardAssessment())
                .shippedQuantity(entity.getShippedQuantity())
                .recalledQuantity(entity.getRecalledQuantity())
                .quarantinedQuantity(entity.getQuarantinedQuantity())
                .disposedQuantity(entity.getDisposedQuantity())
                .unretrievedQuantity(entity.getUnretrievedQuantity())
                .accountedQuantity(accounted)
                .discrepancyQuantity(discrepancy)
                .recoveryRate(entity.getRecoveryRate())
                .isReconciliationBalanced(balanced)
                .disposalMethod(entity.getDisposalMethod())
                .disposalDate(entity.getDisposalDate())
                .disposalWitness(entity.getDisposalWitness())
                .assignedLeader(entity.getAssignedLeader())
                .capaId(entity.getCapaId())
                .capaNumber(entity.getCapaNumber())
                .closureSummary(entity.getClosureSummary())
                .closedDate(entity.getClosedDate())
                .closedBy(entity.getClosedBy())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
