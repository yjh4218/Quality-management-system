package com.example.ims.dto;

import com.example.ims.entity.AuthorityType;
import com.example.ims.entity.ProductRegulatoryType;
import com.example.ims.entity.RecallClass;
import com.example.ims.entity.RecallStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 제품 회수(Product Recall) 발의 및 수량 대사 등록·수정 요청 DTO
 * [사용 위치] VigilanceRecallController (/api/eqms/recalls) 및 제품 회수 관리 모달
 * [주의사항] shippedQuantity(출고 총 수량)와 회수/격리/폐기/미회수 수량 합계 간 대사(Reconciliation)에 사용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductRecallRequest {

    /** 회수 건명/제목 (필수) */
    @NotBlank(message = "회수 건명/제목은 필수입니다.")
    private String title;

    /** 회수 위해성 등급 (1/2/3등급, 필수) */
    @NotNull(message = "회수 위해성 등급은 필수입니다.")
    private RecallClass recallClass;

    /** 관할 규제기관 (MFDS, FDA, EU 등, 필수) */
    @NotNull(message = "규제기관은 필수입니다.")
    private AuthorityType authorityType;

    /** 제품 규제 유형 (필수) */
    @NotNull(message = "제품 규제 유형은 필수입니다.")
    private ProductRegulatoryType regulatoryType;

    /** 회수 진행 상태 */
    private RecallStatus status;

    /** 대상 품목 코드 (필수) */
    @NotBlank(message = "품목코드는 필수입니다.")
    private String itemCode;

    /** 대상 품목명 (필수) */
    @NotBlank(message = "품목명은 필수입니다.")
    private String productName;

    /** 대상 제조번호(LOT 번호, 필수) */
    @NotBlank(message = "대상 LOT 번호는 필수입니다.")
    private String lotNumber;

    /** 유통 시작일 (YYYY-MM-DD) */
    private LocalDate distributionStartDate;
    /** 유통 종료일 (YYYY-MM-DD) */
    private LocalDate distributionEndDate;

    /** 회수 발의 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "회수 발의일자는 필수입니다.")
    private LocalDate initiationDate;

    /** 규제기관 회수계획 보고일 (YYYY-MM-DD) */
    private LocalDate authorityReportDate;
    /** 규제기관 회수 승인/접수 번호 */
    private String authorityApprovalNumber;

    /** 회수 사유 (필수) */
    @NotBlank(message = "회수 사유는 필수입니다.")
    private String recallReason;

    /** 건강 위해성 평가 내용 */
    private String healthHazardAssessment;

    /** 출고 총 수량 (EA, 필수) */
    @NotNull(message = "출고 총 수량은 필수입니다.")
    private Integer shippedQuantity;

    /** 회수 완료 수량 (EA) */
    private Integer recalledQuantity;
    /** 격리 보관 수량 (EA) */
    private Integer quarantinedQuantity;
    /** 폐기 완료 수량 (EA) */
    private Integer disposedQuantity;
    /** 미회수(소진/추적불가) 수량 (EA) */
    private Integer unretrievedQuantity;

    /** 폐기 처리 방법 */
    private String disposalMethod;
    /** 폐기 일자 (YYYY-MM-DD) */
    private LocalDate disposalDate;
    /** 폐기 입회자 성명 */
    private String disposalWitness;

    /** 회수 총괄 책임자 성명 (필수) */
    @NotBlank(message = "회수 책임자는 필수입니다.")
    private String assignedLeader;

    /** 연계 CAPA ID */
    private Long capaId;
    /** 연계 CAPA 관리번호 */
    private String capaNumber;
    /** 회수 종결 종합 요약 */
    private String closureSummary;
}
