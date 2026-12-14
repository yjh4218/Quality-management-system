package com.example.ims.dto;

import com.example.ims.entity.AuditFinding;
import com.example.ims.entity.FindingClassification;
import com.example.ims.entity.FindingStatus;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 내부심사 지적사항 조회 응답 DTO
 * [사용 위치] InternalAuditController 및 내부심사 지적사항 목록/상세 화면
 * [주의사항] fromEntity()에서 연관 InternalAudit, AuditChecklist, Enum 설명을 안전하게 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditFindingResponse {

    /** 지적사항 ID */
    private Long id;
    /** 지적사항 관리번호 */
    private String findingNumber;
    /** 소속 내부심사 ID */
    private Long internalAuditId;
    /** 내부심사 관리번호 */
    private String auditNumber;
    /** 내부심사 제목 */
    private String auditTitle;
    /** 연계 체크리스트 항목 ID */
    private Long auditChecklistId;
    /** 규격 조항 번호 */
    private String clauseNumber;
    /** 지적사항 분류 열거형 */
    private FindingClassification classification;
    /** 지적사항 분류 한글 설명 */
    private String classificationDescription;
    /** 조치 진행 상태 열거형 */
    private FindingStatus status;
    /** 조치 진행 상태 한글 설명 */
    private String statusDescription;
    /** 지적 상세 내용 */
    private String findingDetails;
    /** 규격 요구사항 기준 */
    private String requirementCriteria;
    /** 피심사자 조치 계획 */
    private String auditeeActionPlan;
    /** 조치 기한일 (YYYY-MM-DD) */
    private LocalDate actionDueDate;
    /** 조치 완료일 (YYYY-MM-DD) */
    private LocalDate actionCompletedDate;
    /** 연계 CAPA 번호 */
    private String capaNumber;
    /** 검증자 성명 */
    private String verifiedBy;
    /** 검증 일자 (YYYY-MM-DD) */
    private LocalDate verifiedDate;
    /** 검증 결과 메모 */
    private String verificationNotes;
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

    /**
     * AuditFinding 엔티티를 응답 DTO로 변환합니다.
     * @param finding 내부심사 지적사항 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static AuditFindingResponse fromEntity(AuditFinding finding) {
        if (finding == null) return null;
        // 엔티티 기본 정보 및 연관 심사/체크리스트/Enum 설명 매핑
        return AuditFindingResponse.builder()
                .id(finding.getId())
                .findingNumber(finding.getFindingNumber())
                .internalAuditId(finding.getInternalAudit() != null ? finding.getInternalAudit().getId() : null)
                .auditNumber(finding.getInternalAudit() != null ? finding.getInternalAudit().getAuditNumber() : null)
                .auditTitle(finding.getInternalAudit() != null ? finding.getInternalAudit().getTitle() : null)
                .auditChecklistId(finding.getAuditChecklist() != null ? finding.getAuditChecklist().getId() : null)
                .clauseNumber(finding.getClauseNumber())
                .classification(finding.getClassification())
                .classificationDescription(finding.getClassification() != null ? finding.getClassification().getDescription() : null)
                .status(finding.getStatus())
                .statusDescription(finding.getStatus() != null ? finding.getStatus().getDescription() : null)
                .findingDetails(finding.getFindingDetails())
                .requirementCriteria(finding.getRequirementCriteria())
                .auditeeActionPlan(finding.getAuditeeActionPlan())
                .actionDueDate(finding.getActionDueDate())
                .actionCompletedDate(finding.getActionCompletedDate())
                .capaNumber(finding.getCapaNumber())
                .verifiedBy(finding.getVerifiedBy())
                .verifiedDate(finding.getVerifiedDate())
                .verificationNotes(finding.getVerificationNotes())
                .isDeleted(finding.isDeleted())
                .createdAt(finding.getCreatedAt())
                .updatedAt(finding.getUpdatedAt())
                .createdBy(finding.getCreatedBy())
                .lastModifiedBy(finding.getLastModifiedBy())
                .build();
    }
}
