package com.example.ims.dto;

import com.example.ims.entity.BatchStage;
import com.example.ims.entity.ItemCategory;
import com.example.ims.entity.TraceabilityBatch;
import com.example.ims.entity.TraceabilityQualityStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 배치/LOT 마스터 상세 조회 응답 DTO
 * [사용 위치] TraceabilityController 및 LOT 추적성 목록·상세 화면
 * [주의사항] fromEntity()에서 공정 단계·품목 분류·품질 판정 상태 설명 및 배지 색상(qualityStatusColor) 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraceabilityBatchResponse {

    /** 배치 레코드 ID */
    private Long id;
    /** 배치/LOT 번호 */
    private String batchNumber;
    /** 공정 단계 열거형 */
    private BatchStage batchStage;
    /** 공정 단계 한글 설명 */
    private String batchStageDesc;
    /** 품목 코드 */
    private String itemCode;
    /** 품목명 */
    private String itemName;
    /** 품목 분류 열거형 */
    private ItemCategory itemCategory;
    /** 품목 분류 한글 설명 */
    private String itemCategoryDesc;
    /** 규격/사양 */
    private String specification;
    /** 총 수량 */
    private BigDecimal quantity;
    /** 잔여 수량 */
    private BigDecimal remainingQuantity;
    /** 수량 단위 */
    private String unit;
    /** 제조 일자 (YYYY-MM-DD) */
    private LocalDate manufacturingDate;
    /** 유효 만료일 (YYYY-MM-DD) */
    private LocalDate expirationDate;
    /** 공급사/제조사 */
    private String supplierOrManufacturer;
    /** 제조 라인 */
    private String manufacturingLine;
    /** 보관 위치 */
    private String storageLocation;
    /** 품질 판정 상태 열거형 */
    private TraceabilityQualityStatus qualityStatus;
    /** 품질 판정 상태 한글 설명 */
    private String qualityStatusDesc;
    /** UI 상태 배지 HEX 색상 */
    private String qualityStatusColor;
    /** COA 번호 */
    private String coaNumber;
    /** COA 파일 URL */
    private String coaFileUrl;
    /** 비고 */
    private String notes;
    /** 생성자 아이디 */
    private String createdBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;

    /**
     * TraceabilityBatch 엔티티를 응답 DTO로 변환합니다.
     * @param entity 배치/LOT 마스터 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static TraceabilityBatchResponse fromEntity(TraceabilityBatch entity) {
        if (entity == null) return null;
        // 배치 기본 정보 및 단계·분류·품질상태 설명/색상 null-safe 매핑
        return TraceabilityBatchResponse.builder()
                .id(entity.getId())
                .batchNumber(entity.getBatchNumber())
                .batchStage(entity.getBatchStage())
                .batchStageDesc(entity.getBatchStage() != null ? entity.getBatchStage().getDescription() : "")
                .itemCode(entity.getItemCode())
                .itemName(entity.getItemName())
                .itemCategory(entity.getItemCategory())
                .itemCategoryDesc(entity.getItemCategory() != null ? entity.getItemCategory().getDescription() : "")
                .specification(entity.getSpecification())
                .quantity(entity.getQuantity())
                .remainingQuantity(entity.getRemainingQuantity())
                .unit(entity.getUnit())
                .manufacturingDate(entity.getManufacturingDate())
                .expirationDate(entity.getExpirationDate())
                .supplierOrManufacturer(entity.getSupplierOrManufacturer())
                .manufacturingLine(entity.getManufacturingLine())
                .storageLocation(entity.getStorageLocation())
                .qualityStatus(entity.getQualityStatus())
                .qualityStatusDesc(entity.getQualityStatus() != null ? entity.getQualityStatus().getDescription() : "")
                .qualityStatusColor(entity.getQualityStatus() != null ? entity.getQualityStatus().getColor() : "#94a3b8")
                .coaNumber(entity.getCoaNumber())
                .coaFileUrl(entity.getCoaFileUrl())
                .notes(entity.getNotes())
                .createdBy(entity.getCreatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
