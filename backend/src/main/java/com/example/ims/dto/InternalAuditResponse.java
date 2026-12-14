package com.example.ims.dto;

import com.example.ims.entity.AuditScope;
import com.example.ims.entity.AuditStatus;
import com.example.ims.entity.AuditType;
import com.example.ims.entity.InternalAudit;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 내부심사 계획·실적 및 체크리스트·지적사항 집계 조회 응답 DTO
 * [사용 위치] InternalAuditController 및 내부심사 목록/상세 화면
 * [주의사항] fromEntity()에서 체크리스트 수, 지적사항 수 및 중/치명 부적합 건수를 실시간 집계
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InternalAuditResponse {

    /** 내부심사 ID */
    private Long id;
    /** 심사 관리번호 */
    private String auditNumber;
    /** 심사 제목 */
    private String title;
    /** 심사 유형 열거형 */
    private AuditType auditType;
    /** 심사 유형 한글 설명 */
    private String auditTypeDescription;
    /** 심사 범위 열거형 */
    private AuditScope auditScope;
    /** 심사 범위 한글 설명 */
    private String auditScopeDescription;
    /** 심사 기준 */
    private String criteria;
    /** 계획 시작일 (YYYY-MM-DD) */
    private LocalDate plannedStartDate;
    /** 계획 종료일 (YYYY-MM-DD) */
    private LocalDate plannedEndDate;
    /** 실제 시작일 (YYYY-MM-DD) */
    private LocalDate actualStartDate;
    /** 실제 종료일 (YYYY-MM-DD) */
    private LocalDate actualEndDate;
    /** 피심사 부서 */
    private String auditeeDepartment;
    /** 피심사 부서 책임자 */
    private String auditeeLeadName;
    /** 선임 심사원 */
    private String leadAuditorName;
    /** 선임 심사원 소속 부서 */
    private String leadAuditorDepartment;
    /** 심사팀 구성원 */
    private String auditTeamMembers;
    /** 심사 상태 열거형 */
    private AuditStatus status;
    /** 심사 상태 한글 설명 */
    private String statusDescription;
    /** 종합 결론 */
    private String summaryConclusion;
    /** 승인자 */
    private String approvedBy;
    /** 승인 일자 (YYYY-MM-DD) */
    private LocalDate approvedDate;
    /** 소프트 삭제 여부 */
    private boolean isDeleted;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 최종 수정자 아이디 */
    private String lastModifiedBy;

    /** 등록된 체크리스트 항목 수 */
    private int checklistCount;
    /** 전체 지적사항 건수 */
    private int findingCount;
    /** 중/치명 부적합 지적사항 건수 */
    private int criticalMajorFindingCount;

    /**
     * InternalAudit 엔티티를 응답 DTO로 변환하고 하위 체크리스트·지적사항 건수를 집계합니다.
     * @param audit 내부심사 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static InternalAuditResponse fromEntity(InternalAudit audit) {
        if (audit == null) return null;
        // 1. 체크리스트, 전체 지적사항 및 CRITICAL/MAJOR 지적사항 건수 집계
        int checkCount = audit.getChecklists() != null ? audit.getChecklists().size() : 0;
        int findCount = audit.getFindings() != null ? audit.getFindings().size() : 0;
        int cmCount = audit.getFindings() != null ? (int) audit.getFindings().stream()
                .filter(f -> f.getClassification() != null && 
                        (f.getClassification().name().equals("CRITICAL") || f.getClassification().name().equals("MAJOR")))
                .count() : 0;

        // 2. 심사 기본 정보, Enum 설명 및 집계 카운트 매핑
        return InternalAuditResponse.builder()
                .id(audit.getId())
                .auditNumber(audit.getAuditNumber())
                .title(audit.getTitle())
                .auditType(audit.getAuditType())
                .auditTypeDescription(audit.getAuditType() != null ? audit.getAuditType().getDescription() : null)
                .auditScope(audit.getAuditScope())
                .auditScopeDescription(audit.getAuditScope() != null ? audit.getAuditScope().getDescription() : null)
                .criteria(audit.getCriteria())
                .plannedStartDate(audit.getPlannedStartDate())
                .plannedEndDate(audit.getPlannedEndDate())
                .actualStartDate(audit.getActualStartDate())
                .actualEndDate(audit.getActualEndDate())
                .auditeeDepartment(audit.getAuditeeDepartment())
                .auditeeLeadName(audit.getAuditeeLeadName())
                .leadAuditorName(audit.getLeadAuditorName())
                .leadAuditorDepartment(audit.getLeadAuditorDepartment())
                .auditTeamMembers(audit.getAuditTeamMembers())
                .status(audit.getStatus())
                .statusDescription(audit.getStatus() != null ? audit.getStatus().getDescription() : null)
                .summaryConclusion(audit.getSummaryConclusion())
                .approvedBy(audit.getApprovedBy())
                .approvedDate(audit.getApprovedDate())
                .isDeleted(audit.isDeleted())
                .createdAt(audit.getCreatedAt())
                .updatedAt(audit.getUpdatedAt())
                .createdBy(audit.getCreatedBy())
                .lastModifiedBy(audit.getLastModifiedBy())
                .checklistCount(checkCount)
                .findingCount(findCount)
                .criticalMajorFindingCount(cmCount)
                .build();
    }
}
