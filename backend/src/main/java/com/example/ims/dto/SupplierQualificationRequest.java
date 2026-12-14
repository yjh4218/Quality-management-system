package com.example.ims.dto;

import com.example.ims.entity.SupplierApprovalStatus;
import com.example.ims.entity.SupplierGrade;
import com.example.ims.entity.SupplierType;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 공급업체 품질 적격성 승인(ASL) 등록 및 수정 요청 DTO
 * [사용 위치] SupplierManagementController (/api/eqms/suppliers/qualifications) 및 공급업체 등록 모달
 * [주의사항] supplierCode 미입력 시 SUP-yyyyMM-xxx 자동 채번
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupplierQualificationRequest {

    /** 공급업체 관리코드 (비어 있으면 서버 자동 채번 SUP-yyyyMM-xxx) */
    private String supplierCode; // 비어있으면 자동채번 SUP-yyyyMM-xxx

    /** 대상 제조사 마스터 ID (필수) */
    @NotNull(message = "제조사 ID는 필수입니다.")
    private Long manufacturerId;

    /** 공급업체 유형 (원자재/포장재/OEM 등, 필수) */
    @NotNull(message = "공급업체 유형은 필수입니다.")
    private SupplierType supplierType;

    /** 적격성 승인 상태 (기본값: PENDING_QUALIFICATION) */
    @Builder.Default
    private SupplierApprovalStatus approvalStatus = SupplierApprovalStatus.PENDING_QUALIFICATION;

    /** 초기 공급업체 등급 (기본값: GRADE_B) */
    @Builder.Default
    private SupplierGrade supplierGrade = SupplierGrade.GRADE_B;

    /** 공급 리스크 수준 (HIGH, MEDIUM, LOW, 기본값: MEDIUM) */
    @Builder.Default
    private String riskLevel = "MEDIUM";

    /** 보유 ISO/품질 인증 내역 */
    private String isoCertifications;
    /** 사업자등록번호 */
    private String businessRegistrationNumber;
    /** 최초 승인 일자 (YYYY-MM-DD) */
    private LocalDate initialApprovalDate;
    /** 최근 실사 일자 (YYYY-MM-DD) */
    private LocalDate lastAuditDate;
    /** 차기 평가 예정일 (YYYY-MM-DD) */
    private LocalDate nextEvaluationDate;
    /** 공급 품목 및 위탁 범위 */
    private String scopeOfSupply;
    /** 적격성 검토 비고 */
    private String qualificationNotes;
    /** 최종 승인자 성명 */
    private String approvedBy;
}
