package com.example.ims.dto;

import com.example.ims.entity.SupplierApprovalStatus;
import com.example.ims.entity.SupplierGrade;
import com.example.ims.entity.SupplierQualification;
import com.example.ims.entity.SupplierType;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 공급업체 품질 적격성 승인(ASL) 조회 응답 DTO
 * [사용 위치] SupplierManagementController 및 공급업체 적격성 목록·상세 화면
 * [주의사항] fromEntity()에서 연관 Manufacturer 정보 및 각 Enum 한글 설명을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupplierQualificationResponse {

    /** 적격성 레코드 ID */
    private Long id;
    /** 공급업체 관리코드 */
    private String supplierCode;
    /** 제조사 ID */
    private Long manufacturerId;
    /** 제조사명 */
    private String manufacturerName;
    /** 제조사 구분 */
    private String manufacturerCategory;
    /** 공급업체 유형 열거형 */
    private SupplierType supplierType;
    /** 공급업체 유형 한글 설명 */
    private String supplierTypeDesc;
    /** 승인 상태 열거형 */
    private SupplierApprovalStatus approvalStatus;
    /** 승인 상태 한글 설명 */
    private String approvalStatusDesc;
    /** 공급업체 등급 열거형 */
    private SupplierGrade supplierGrade;
    /** 공급업체 등급 한글 설명 */
    private String supplierGradeDesc;
    /** 리스크 수준 */
    private String riskLevel;
    /** 보유 ISO 인증 */
    private String isoCertifications;
    /** 사업자등록번호 */
    private String businessRegistrationNumber;
    /** 최초 승인일 (YYYY-MM-DD) */
    private LocalDate initialApprovalDate;
    /** 최근 실사일 (YYYY-MM-DD) */
    private LocalDate lastAuditDate;
    /** 차기 평가 예정일 (YYYY-MM-DD) */
    private LocalDate nextEvaluationDate;
    /** 공급 범위 */
    private String scopeOfSupply;
    /** 적격성 비고 */
    private String qualificationNotes;
    /** 승인자 */
    private String approvedBy;
    /** 생성자 아이디 */
    private String createdBy;
    /** 수정자 아이디 */
    private String updatedBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;

    /**
     * SupplierQualification 엔티티를 응답 DTO로 변환합니다.
     * @param entity 공급업체 적격성 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static SupplierQualificationResponse fromEntity(SupplierQualification entity) {
        if (entity == null) return null;
        // 제조사 기본 정보 및 유형/상태/등급 Enum 설명 null-safe 매핑
        return SupplierQualificationResponse.builder()
                .id(entity.getId())
                .supplierCode(entity.getSupplierCode())
                .manufacturerId(entity.getManufacturer() != null ? entity.getManufacturer().getId() : null)
                .manufacturerName(entity.getManufacturer() != null ? entity.getManufacturer().getName() : null)
                .manufacturerCategory(entity.getManufacturer() != null ? entity.getManufacturer().getCategory() : null)
                .supplierType(entity.getSupplierType())
                .supplierTypeDesc(entity.getSupplierType() != null ? entity.getSupplierType().getDescription() : null)
                .approvalStatus(entity.getApprovalStatus())
                .approvalStatusDesc(entity.getApprovalStatus() != null ? entity.getApprovalStatus().getDescription() : null)
                .supplierGrade(entity.getSupplierGrade())
                .supplierGradeDesc(entity.getSupplierGrade() != null ? entity.getSupplierGrade().getDescription() : null)
                .riskLevel(entity.getRiskLevel())
                .isoCertifications(entity.getIsoCertifications())
                .businessRegistrationNumber(entity.getBusinessRegistrationNumber())
                .initialApprovalDate(entity.getInitialApprovalDate())
                .lastAuditDate(entity.getLastAuditDate())
                .nextEvaluationDate(entity.getNextEvaluationDate())
                .scopeOfSupply(entity.getScopeOfSupply())
                .qualificationNotes(entity.getQualificationNotes())
                .approvedBy(entity.getApprovedBy())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
