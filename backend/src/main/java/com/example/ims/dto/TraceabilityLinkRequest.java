package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * [기능 정의] 상위(원료/벌크) LOT와 하위(벌크/완제품) LOT 간 투입 연결 생성 요청 DTO
 * [사용 위치] TraceabilityController (/api/eqms/traceability/links) 및 LOT 투입 연결 모달
 * [주의사항] parentBatchNumber, childBatchNumber, inputQuantity, linkDate는 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraceabilityLinkRequest {

    /** 투입된 부모(원료/포장재/벌크) LOT 번호 (필수) */
    @NotBlank(message = "부모(투입) LOT 번호는 필수입니다.")
    private String parentBatchNumber;

    /** 산출된 자식(벌크/완제품) LOT 번호 (필수) */
    @NotBlank(message = "자식(산출) LOT 번호는 필수입니다.")
    private String childBatchNumber;

    /** 투입 공정 단계명 */
    private String processStep;

    /** 투입 수량 (필수) */
    @NotNull(message = "투입 수량은 필수입니다.")
    private BigDecimal inputQuantity;

    /** 투입 수량 단위 (kg, EA 등) */
    private String inputUnit;

    /** 공정 수율 (%) */
    private BigDecimal yieldRatio;

    /** 투입/연결 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "투입일자는 필수입니다.")
    private LocalDate linkDate;

    /** 작업자 성명 */
    private String operatorName;

    /** 비고 */
    private String notes;
}
