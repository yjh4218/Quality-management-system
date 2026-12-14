package com.example.ims.dto;

import com.example.ims.entity.TraceabilityLink;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] LOT 간 양방향 투입 연결 관계 조회 응답 DTO
 * [사용 위치] TraceabilityController 및 추적성 트리/매트릭스 화면
 * [주의사항] fromEntity()는 기본 연결 필드를 매핑하며 부모/자식 품목명은 서비스 계층에서 보강 가능
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraceabilityLinkResponse {

    /** 연결 레코드 ID */
    private Long id;
    /** 부모(투입) LOT 번호 */
    private String parentBatchNumber;
    /** 부모 품목명 */
    private String parentItemName;
    /** 자식(산출) LOT 번호 */
    private String childBatchNumber;
    /** 자식 품목명 */
    private String childItemName;
    /** 공정 단계명 */
    private String processStep;
    /** 투입 수량 */
    private BigDecimal inputQuantity;
    /** 투입 단위 */
    private String inputUnit;
    /** 공정 수율 (%) */
    private BigDecimal yieldRatio;
    /** 투입 일자 (YYYY-MM-DD) */
    private LocalDate linkDate;
    /** 작업자 성명 */
    private String operatorName;
    /** 비고 */
    private String notes;
    /** 생성자 아이디 */
    private String createdBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;

    /**
     * TraceabilityLink 엔티티를 응답 DTO로 변환합니다.
     * @param entity LOT 투입 연결 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static TraceabilityLinkResponse fromEntity(TraceabilityLink entity) {
        if (entity == null) return null;
        // 부모/자식 LOT 번호, 투입 수량, 수율 및 감사추적 필드 매핑
        return TraceabilityLinkResponse.builder()
                .id(entity.getId())
                .parentBatchNumber(entity.getParentBatchNumber())
                .childBatchNumber(entity.getChildBatchNumber())
                .processStep(entity.getProcessStep())
                .inputQuantity(entity.getInputQuantity())
                .inputUnit(entity.getInputUnit())
                .yieldRatio(entity.getYieldRatio())
                .linkDate(entity.getLinkDate())
                .operatorName(entity.getOperatorName())
                .notes(entity.getNotes())
                .createdBy(entity.getCreatedBy())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
