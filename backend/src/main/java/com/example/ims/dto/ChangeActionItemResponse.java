package com.example.ims.dto;

import com.example.ims.entity.ChangeActionItem;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 변경실행 조치항목 조회 응답 DTO
 * [사용 위치] ChangeRequestResponse 하위 actionItems 및 변경관리 상세 화면
 * [주의사항] fromEntity()에서 부모 ChangeRequest ID null 안전 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChangeActionItemResponse {

    /** 조치항목 ID */
    private Long id;
    /** 소속 변경요청 ID */
    private Long changeRequestId;
    /** 실행 순번 */
    private Integer actionOrder;
    /** 조치 과제명 */
    private String actionTitle;
    /** 상세 내용 */
    private String actionDetails;
    /** 담당자 성명 */
    private String assignedPerson;
    /** 담당 부서명 */
    private String assignedDepartment;
    /** 완료 예정일 (YYYY-MM-DD) */
    private LocalDate dueDate;
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate completionDate;
    /** 진행 상태 */
    private String status;
    /** 증빙 문서 URL */
    private String evidenceDocUrl;
    /** 검증 메모 */
    private String verificationNotes;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
    /** 생성자 아이디 */
    private String createdBy;

    /**
     * ChangeActionItem 엔티티를 응답 DTO로 변환합니다.
     * @param entity 변경실행 조치항목 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static ChangeActionItemResponse fromEntity(ChangeActionItem entity) {
        if (entity == null) return null;
        // 조치항목 상세 필드 및 부모 변경요청 ID 매핑
        return ChangeActionItemResponse.builder()
                .id(entity.getId())
                .changeRequestId(entity.getChangeRequest() != null ? entity.getChangeRequest().getId() : null)
                .actionOrder(entity.getActionOrder())
                .actionTitle(entity.getActionTitle())
                .actionDetails(entity.getActionDetails())
                .assignedPerson(entity.getAssignedPerson())
                .assignedDepartment(entity.getAssignedDepartment())
                .dueDate(entity.getDueDate())
                .completionDate(entity.getCompletionDate())
                .status(entity.getStatus())
                .evidenceDocUrl(entity.getEvidenceDocUrl())
                .verificationNotes(entity.getVerificationNotes())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .createdBy(entity.getCreatedBy())
                .build();
    }
}
