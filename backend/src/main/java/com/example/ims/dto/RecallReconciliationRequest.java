package com.example.ims.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 제품 회수(Product Recall) 수량 대사(출고 vs 회수·격리·폐기·미회수) 실적 등록 요청 DTO
 * [사용 위치] VigilanceRecallController (/api/eqms/recalls/{id}/reconcile) 및 회수 수량 대사 모달
 * [주의사항] shippedQuantity와 recalledQuantity는 필수 입력이며 EA(개) 단위 사용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecallReconciliationRequest {

    /** 출고 총 수량 (EA, 필수) */
    @NotNull(message = "출고 총 수량은 필수입니다.")
    private Integer shippedQuantity;

    /** 회수 완료 수량 (EA, 필수) */
    @NotNull(message = "회수 수량은 필수입니다.")
    private Integer recalledQuantity;

    /** 격리 보관 수량 (EA) */
    private Integer quarantinedQuantity;
    /** 폐기 완료 수량 (EA) */
    private Integer disposedQuantity;
    /** 미회수 수량 (EA) */
    private Integer unretrievedQuantity;

    /** 폐기 처리 방법 */
    private String disposalMethod;
    /** 폐기 일자 (YYYY-MM-DD) */
    private LocalDate disposalDate;
    /** 폐기 입회자 성명 */
    private String disposalWitness;
    /** 수량 대사 검토 비고 */
    private String reconciliationNotes;
}
