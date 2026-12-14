package com.example.ims.dto;

import com.example.ims.entity.AuditScope;
import com.example.ims.entity.AuditStatus;
import com.example.ims.entity.AuditType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 내부심사(자체점검) 계획 등록 및 실적 수정 요청 DTO
 * [사용 위치] InternalAuditController (/api/eqms/internal-audits) 및 내부심사 등록 모달
 * [주의사항] 심사 제목, 유형, 범위, 계획 시작/종료일, 피심사부서/책임자, 선임심사원 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InternalAuditRequest {

    /** 내부심사 제목 (필수) */
    @NotBlank(message = "심사 제목은 필수입니다.")
    private String title;

    /** 심사 유형 (정기/특별/공급업체 등, 필수) */
    @NotNull(message = "심사 유형은 필수입니다.")
    private AuditType auditType;

    /** 심사 적용 규격 범위 (ISO 13485, ISO 22716 등, 필수) */
    @NotNull(message = "심사 범위는 필수입니다.")
    private AuditScope auditScope;

    /** 심사 기준 상세 */
    private String criteria;

    /** 심사 계획 시작일 (YYYY-MM-DD, 필수) */
    @NotNull(message = "심사 계획 시작일은 필수입니다.")
    private LocalDate plannedStartDate;

    /** 심사 계획 종료일 (YYYY-MM-DD, 필수) */
    @NotNull(message = "심사 계획 종료일은 필수입니다.")
    private LocalDate plannedEndDate;

    /** 실제 심사 시작일 (YYYY-MM-DD) */
    private LocalDate actualStartDate;
    /** 실제 심사 종료일 (YYYY-MM-DD) */
    private LocalDate actualEndDate;

    /** 피심사 부서명 (필수) */
    @NotBlank(message = "피심사 부서는 필수입니다.")
    private String auditeeDepartment;

    /** 피심사 부서 책임자 성명 (필수) */
    @NotBlank(message = "피심사 부서 책임자는 필수입니다.")
    private String auditeeLeadName;

    /** 선임 심사원 성명 (필수) */
    @NotBlank(message = "선임 심사원은 필수입니다.")
    private String leadAuditorName;

    /** 선임 심사원 소속 부서 (필수) */
    @NotBlank(message = "선임 심사원 소속 부서는 필수입니다.")
    private String leadAuditorDepartment;

    /** 심사팀 구성원 명단 */
    private String auditTeamMembers;

    /** 심사 진행 상태 */
    private AuditStatus status;
    /** 심사 종합 결론 */
    private String summaryConclusion;
    /** 보고서 최종 승인자 성명 */
    private String approvedBy;
    /** 보고서 승인 일자 (YYYY-MM-DD) */
    private LocalDate approvedDate;
}
