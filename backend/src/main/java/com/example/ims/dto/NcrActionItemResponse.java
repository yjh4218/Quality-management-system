package com.example.ims.dto;

import com.example.ims.entity.NcrActionItem;
import com.example.ims.entity.NcrActionStatus;
import com.example.ims.entity.NcrActionType;
import com.example.ims.entity.VerificationResult;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] NCR(부적합품 보고서) 후속 조치과제 조회 응답 DTO
 * [사용 위치] NonConformanceReportResponse 하위 actionItems 및 NCR 상세 화면
 * [주의사항] from()에서 연관 NCR ID 및 각 Enum 한글 설명을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrActionItemResponse {

    /** 조치과제 ID */
    private Long id;
    /** 소속 NCR ID */
    private Long ncrId;
    /** 항목 순번 */
    private Integer itemOrder;
    /** 조치 유형 열거형 */
    private NcrActionType actionType;
    /** 조치 유형 한글 설명 */
    private String actionTypeDescription;
    /** 조치 과제 내용 */
    private String description;
    /** 담당자 성명 */
    private String assignee;
    /** 완료 예정일 (YYYY-MM-DD) */
    private LocalDate dueDate;
    /** 실제 완료 일시 */
    private LocalDateTime completedAt;
    /** 진행 상태 열거형 */
    private NcrActionStatus status;
    /** 진행 상태 한글 설명 */
    private String statusDescription;
    /** 검증 결과 열거형 */
    private VerificationResult verificationResult;
    /** 검증 결과 한글 설명 */
    private String verificationResultDescription;
    /** 검증자 성명 */
    private String verifiedBy;
    /** 검증 일시 */
    private LocalDateTime verifiedAt;
    /** 검증 의견 메모 */
    private String verificationNotes;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 생성자 아이디 */
    private String createdBy;

    /**
     * NcrActionItem 엔티티를 응답 DTO로 변환합니다.
     * @param entity NCR 조치과제 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static NcrActionItemResponse from(NcrActionItem entity) {
        if (entity == null) return null;
        // 조치과제 기본 속성, 연관 NCR ID 및 유형/상태/검증결과 설명 매핑
        return NcrActionItemResponse.builder()
                .id(entity.getId())
                .ncrId(entity.getNcrReport() != null ? entity.getNcrReport().getId() : null)
                .itemOrder(entity.getItemOrder())
                .actionType(entity.getActionType())
                .actionTypeDescription(entity.getActionType() != null ? entity.getActionType().getDescription() : null)
                .description(entity.getDescription())
                .assignee(entity.getAssignee())
                .dueDate(entity.getDueDate())
                .completedAt(entity.getCompletedAt())
                .status(entity.getStatus())
                .statusDescription(entity.getStatus() != null ? entity.getStatus().getDescription() : null)
                .verificationResult(entity.getVerificationResult())
                .verificationResultDescription(entity.getVerificationResult() != null ? entity.getVerificationResult().getDescription() : null)
                .verifiedBy(entity.getVerifiedBy())
                .verifiedAt(entity.getVerifiedAt())
                .verificationNotes(entity.getVerificationNotes())
                .createdAt(entity.getCreatedAt())
                .createdBy(entity.getCreatedBy())
                .build();
    }
}
