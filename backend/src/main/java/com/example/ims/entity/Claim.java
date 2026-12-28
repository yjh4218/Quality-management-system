package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 고객 클레임 접수·원인분석·대책수립·종결(0~5단계) 워크플로우 마스터 엔티티입니다.
 * [매핑 테이블명] `claims`
 * [주요 연관관계(FK)] `claimPhotos` (`@ElementCollection`), `safetyEvaluationId` (불만 안전성 평가 논리 연계)
 * [감사/동시성 정책] `@SQLRestriction` 기반 `is_deleted` 소프트 삭제, `claim_number` 유니크 제약, Bean Validation 적용
 */
@Entity
@Table(name = "claims", indexes = {
    @Index(name = "idx_claim_number", columnList = "claimNumber"),
    @Index(name = "idx_claims_receipt_mfr", columnList = "receiptDate DESC, manufacturer"),
    @Index(name = "idx_claim_receipt_date", columnList = "receiptDate"),
    @Index(name = "idx_claim_item_code", columnList = "itemCode"),
    @Index(name = "idx_claim_product_name", columnList = "productName"),
    @Index(name = "idx_claim_manufacturer", columnList = "manufacturer"),
    @Index(name = "idx_claim_shared_with_manufacturer", columnList = "sharedWithManufacturer")
})
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
public class Claim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(unique = true)
    private String claimNumber;
    
    @Builder.Default
    @Column(name = "is_deleted", columnDefinition = "boolean default false")
    private Boolean deleted = false;

    public boolean isDeleted() {
        return deleted != null && deleted;
    }

    public void setIsDeleted(boolean val) {
        this.deleted = val;
    }

    private LocalDateTime deletedAt;

    // 접수부서 (CS/영업) 필드
    @jakarta.validation.constraints.NotNull(message = "접수일자는 필수입니다.")
    private LocalDate receiptDate;

    @jakarta.validation.constraints.NotBlank(message = "국가는 필수입니다.")
    private String country;

    @jakarta.validation.constraints.NotBlank(message = "품목코드는 필수입니다.")
    private String itemCode;

    @jakarta.validation.constraints.NotBlank(message = "제품명은 필수입니다.")
    private String productName;

    @Column(name = "lot_number")
    private String lotNumber;

    @Builder.Default
    @Column(name = "is_lot_unknown")
    private Boolean isLotUnknown = false;

    @Column(name = "complaint_category")
    private String complaintCategory; // QUALITY_DEFECT, ADVERSE_EVENT, SERVICE_LOGISTICS, LABELING_PACKAGING, OTHER

    @Column(name = "product_type")
    private String productType; // COSMETIC, MEDICAL_DEVICE, GENERAL

    @Builder.Default
    @Column(name = "safety_eval_required")
    private Boolean safetyEvalRequired = false;

    @Column(name = "safety_evaluation_id")
    private Long safetyEvaluationId;

    @jakarta.validation.constraints.NotBlank(message = "제조사는 필수입니다.")
    private String manufacturer;
    private Integer occurrenceQty;
    
    private String primaryCategory;
    private String secondaryCategory;
    private String tertiaryCategory;
    
    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String claimContent;
    
    @Builder.Default
    private String qualityCheckNeeded = "필요"; // "필요", "불필요"
    
    private String consumerReplyNeeded; // "필요", "불필요"
    private String productRetrievalNeeded; // "필요", "불필요"
    private LocalDate expectedRetrievalDate;
    private LocalDate recallDate; // 실제 제품 회수 일자

    // 품질/제조사 부서 필드
    @Builder.Default
    private String qualityStatus = "0단계 (접수 대기)"; 

    private boolean sharedWithManufacturer; // [고도화 3] 제조사 노출 여부 스위치
    private LocalDate terminationDate;    // [고도화 2] 5단계 종결 시점

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "claim_photos", joinColumns = @JoinColumn(name = "claim_id"))
    @Column(name = "photo_url", columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private java.util.List<String> claimPhotos = new java.util.ArrayList<>();
    
    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String rootCauseAnalysis;
    
    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String preventativeAction;
    
    @Builder.Default
    private String qualityReceivedReturnedProduct = "미수령"; // "수령", "미수령"
    private LocalDate qualityReceivedDate;
    
    private String manufacturerResponsePdf; // PDF 파일 경로 (증빙)

    // [추가] 제조사 담당자 기재 및 상태 필드
    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String mfrRootCauseAnalysis;
    
    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String mfrPreventativeAction;
    
    @Builder.Default
    private String mfrStatus = "0단계 (접수 대기)"; // "0단계 (접수 대기)", "1단계...", "5단계..."

    @Builder.Default
    private String mfrRecallStatus = "미회수"; // [추가] "회수", "미회수"
    private LocalDate mfrRecallDate; // [추가] 제조사 측 제품 회수 일자
    private LocalDate mfrTerminationDate; // [추가] 제조사 측 클레임 종결 일자

    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String qualityRemarks; // [신설] 품질팀 비고

    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String mfrRemarks; // [신설] 제조사 비고

    @org.springframework.data.annotation.CreatedDate
    private LocalDateTime createdAt;
    
    @org.springframework.data.annotation.LastModifiedDate
    private LocalDateTime updatedAt;

    private LocalDateTime emailSentAt; // 제조사 메일 발송 일시

    @Builder.Default
    private Boolean isCriticalClaim = false;

    @Builder.Default
    private String criticalRequestStatus = "PENDING"; // PENDING, SUBMITTED, RE_REQUESTED, APPROVED

    @Version
    private Long version;

    /* 종결 취소 요청 값. 종결일 null 은 "안 보냄"이므로 취소는 따로 받는다. */
    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private boolean cancelTermination;
    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private String terminationCancelReason;
    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private boolean cancelMfrTermination;
    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private String mfrTerminationCancelReason;

    /* 화면에서 비운 날짜 항목 이름. 날짜 null 은 "안 보냄"이므로 지우기는 따로 받는다. */
    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private java.util.List<String> clearedDates;
}

