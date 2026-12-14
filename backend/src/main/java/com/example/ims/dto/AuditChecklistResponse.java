package com.example.ims.dto;

import com.example.ims.entity.AuditChecklist;
import com.example.ims.entity.ChecklistResult;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 내부심사 체크리스트 항목 조회 응답 DTO
 * [사용 위치] InternalAuditController 및 내부심사 상세 체크리스트 탭
 * [주의사항] fromEntity()에서 internalAudit 및 result null 안전 매핑 수행
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditChecklistResponse {

    /** 체크리스트 항목 ID */
    private Long id;
    /** 소속 내부심사 ID */
    private Long internalAuditId;
    /** 내부심사 관리번호 */
    private String auditNumber;
    /** 규격 조항 번호 */
    private String clauseNumber;
    /** 점검 항목(체크포인트) */
    private String checkpoint;
    /** 심사 방법 */
    private String auditMethod;
    /** 객관적 증빙 내용 */
    private String evidenceNotes;
    /** 판정 결과 열거형 */
    private ChecklistResult result;
    /** 판정 결과 한글 설명 */
    private String resultDescription;
    /** 심사자 성명 */
    private String auditedBy;
    /** 심사 일자 (YYYY-MM-DD) */
    private LocalDate auditedDate;
    /** 비고 */
    private String remarks;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 최종 수정자 아이디 */
    private String lastModifiedBy;

    /**
     * AuditChecklist 엔티티를 응답 DTO로 변환합니다.
     * @param checklist 내부심사 체크리스트 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static AuditChecklistResponse fromEntity(AuditChecklist checklist) {
        if (checklist == null) return null;
        // 엔티티 기본 필드 및 연관 내부심사·판정 결과 설명 매핑
        return AuditChecklistResponse.builder()
                .id(checklist.getId())
                .internalAuditId(checklist.getInternalAudit() != null ? checklist.getInternalAudit().getId() : null)
                .auditNumber(checklist.getInternalAudit() != null ? checklist.getInternalAudit().getAuditNumber() : null)
                .clauseNumber(checklist.getClauseNumber())
                .checkpoint(checklist.getCheckpoint())
                .auditMethod(checklist.getAuditMethod())
                .evidenceNotes(checklist.getEvidenceNotes())
                .result(checklist.getResult())
                .resultDescription(checklist.getResult() != null ? checklist.getResult().getDescription() : null)
                .auditedBy(checklist.getAuditedBy())
                .auditedDate(checklist.getAuditedDate())
                .remarks(checklist.getRemarks())
                .createdAt(checklist.getCreatedAt())
                .updatedAt(checklist.getUpdatedAt())
                .createdBy(checklist.getCreatedBy())
                .lastModifiedBy(checklist.getLastModifiedBy())
                .build();
    }
}
