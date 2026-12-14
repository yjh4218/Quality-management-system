package com.example.ims.dto;

import com.example.ims.entity.BatchStage;
import com.example.ims.entity.ItemCategory;
import com.example.ims.entity.TraceabilityQualityStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * [기능 정의] 원료·벌크·완제품 배치/LOT 마스터 등록 및 수정 요청 DTO
 * [사용 위치] TraceabilityController (/api/eqms/traceability/batches) 및 LOT 등록 모달
 * [주의사항] batchNumber 미입력 시 공정 단계에 따라 자동 채번, quantity는 BigDecimal 정밀 수량
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraceabilityBatchRequest {

    /** 배치/LOT 번호 (자동 채번 또는 수기 입력) */
    private String batchNumber; // 자동 채번 또는 수기 입력

    /** 제조 공정 단계 (RAW_MATERIAL, BULK, FINISHED_GOOD 등, 필수) */
    @NotNull(message = "공정 단계는 필수입니다.")
    private BatchStage batchStage;

    /** 품목 코드 (필수) */
    @NotBlank(message = "품목코드는 필수입니다.")
    private String itemCode;

    /** 품목명 (필수) */
    @NotBlank(message = "품목명은 필수입니다.")
    private String itemName;

    /** 품목 규제 분류 (필수) */
    @NotNull(message = "품목 분류는 필수입니다.")
    private ItemCategory itemCategory;

    /** 규격/사양 */
    private String specification;

    /** 총 입고/생산 수량 (필수) */
    @NotNull(message = "수량은 필수입니다.")
    private BigDecimal quantity;

    /** 현재 잔여 재고 수량 */
    private BigDecimal remainingQuantity;

    /** 수량 단위 (EA, kg, g 등) */
    private String unit;

    /** 제조 일자 (YYYY-MM-DD) */
    private LocalDate manufacturingDate;

    /** 사용기한/유효기간 만료일 (YYYY-MM-DD) */
    private LocalDate expirationDate;

    /** 공급사 또는 위탁 제조사명 */
    private String supplierOrManufacturer;

    /** 제조 라인명 */
    private String manufacturingLine;

    /** 보관 창고/위치 */
    private String storageLocation;

    /** 배치 품질 판정 상태 */
    private TraceabilityQualityStatus qualityStatus;

    /** 시험성적서(COA) 번호 */
    private String coaNumber;

    /** 시험성적서 파일 URL */
    private String coaFileUrl;

    /** 비고 */
    private String notes;
}
