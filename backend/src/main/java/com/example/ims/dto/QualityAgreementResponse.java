package com.example.ims.dto;

import com.example.ims.entity.AgreementStatus;
import com.example.ims.entity.AgreementType;
import com.example.ims.entity.QualityAgreement;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 협력 제조사 품질협약서(QAA) 조회 응답 DTO
 * [사용 위치] SupplierManagementController 및 품질협약서 목록/상세 화면
 * [주의사항] fromEntity()에서 연관 Manufacturer, SupplierQualification 및 Enum 설명을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QualityAgreementResponse {

    /** 협약서 ID */
    private Long id;
    /** 협약서 관리번호 */
    private String agreementNumber;
    /** 제조사 ID */
    private Long manufacturerId;
    /** 제조사명 */
    private String manufacturerName;
    /** 연계 적격성 평가 ID */
    private Long qualificationId;
    /** 연계 공급업체 코드 */
    private String supplierCode;
    /** 협약서 제목 */
    private String title;
    /** 협약 유형 열거형 */
    private AgreementType agreementType;
    /** 협약 유형 한글 설명 */
    private String agreementTypeDesc;
    /** 발효 일자 (YYYY-MM-DD) */
    private LocalDate effectiveDate;
    /** 만료 일자 (YYYY-MM-DD) */
    private LocalDate expiryDate;
    /** 법정 보존 만료일 (YYYY-MM-DD) */
    private LocalDate retentionExpiryDate;
    /** 자동 갱신 여부 */
    private Boolean autoRenewal;
    /** 만료 사전 통보 일수 */
    private Integer renewalNoticeDays;
    /** 협약 상태 열거형 */
    private AgreementStatus agreementStatus;
    /** 협약 상태 한글 설명 */
    private String agreementStatusDesc;
    /** 변경 통보 의무 내용 */
    private String changeNotificationObligation;
    /** 실사권 보장 여부 */
    private Boolean auditRightsConfirmed;
    /** 협약서 파일 URL */
    private String agreementDocUrl;
    /** 협약서 파일명 */
    private String documentFileName;
    /** 비고 */
    private String notes;
    /** 생성자 아이디 */
    private String createdBy;
    /** 수정자 아이디 */
    private String updatedBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;

    /**
     * QualityAgreement 엔티티를 응답 DTO로 변환합니다.
     * @param entity 품질협약서 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static QualityAgreementResponse fromEntity(QualityAgreement entity) {
        if (entity == null) return null;
        // 협약서 기본정보 및 제조사/적격성/유형·상태 설명 null-safe 매핑
        return QualityAgreementResponse.builder()
                .id(entity.getId())
                .agreementNumber(entity.getAgreementNumber())
                .manufacturerId(entity.getManufacturer() != null ? entity.getManufacturer().getId() : null)
                .manufacturerName(entity.getManufacturer() != null ? entity.getManufacturer().getName() : null)
                .qualificationId(entity.getQualification() != null ? entity.getQualification().getId() : null)
                .supplierCode(entity.getQualification() != null ? entity.getQualification().getSupplierCode() : null)
                .title(entity.getTitle())
                .agreementType(entity.getAgreementType())
                .agreementTypeDesc(entity.getAgreementType() != null ? entity.getAgreementType().getDescription() : null)
                .effectiveDate(entity.getEffectiveDate())
                .expiryDate(entity.getExpiryDate())
                .retentionExpiryDate(entity.getRetentionExpiryDate())
                .autoRenewal(entity.getAutoRenewal())
                .renewalNoticeDays(entity.getRenewalNoticeDays())
                .agreementStatus(entity.getAgreementStatus())
                .agreementStatusDesc(entity.getAgreementStatus() != null ? entity.getAgreementStatus().getDescription() : null)
                .changeNotificationObligation(entity.getChangeNotificationObligation())
                .auditRightsConfirmed(entity.getAuditRightsConfirmed())
                .agreementDocUrl(entity.getAgreementDocUrl())
                .documentFileName(entity.getDocumentFileName())
                .notes(entity.getNotes())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
