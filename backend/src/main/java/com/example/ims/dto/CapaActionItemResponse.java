package com.example.ims.dto;

import com.example.ims.entity.CapaActionItem;
import com.example.ims.entity.CapaActionType;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] CAPA 세부 시정·예방조치 과제 조회 응답 DTO
 * [사용 위치] CapaResponse 하위 actionItems 및 CAPA 상세 드로어
 * [주의사항] fromEntity()에서 부모 CapaRecord ID 및 조치 유형 설명을 안전 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CapaActionItemResponse {

    /** 조치과제 ID */
    private Long id;
    /** 소속 CAPA ID */
    private Long capaId;
    /** 조치 유형 열거형 */
    private CapaActionType actionType;
    /** 조치 유형 한글 설명 */
    private String actionTypeDescription;
    /** 조치과제 제목 */
    private String title;
    /** 상세 실행 내용 */
    private String description;
    /** 실행 담당자 */
    private String assignedTo;
    /** 목표 완료일 (YYYY-MM-DD) */
    private LocalDate targetDate;
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate completionDate;
    /** 진행 상태 */
    private String status;
    /** 완료 처리 메모 */
    private String completionNotes;
    /** 효과성 검증 메모 */
    private String verificationNotes;
    /** 검증자 성명 */
    private String verifiedBy;
    /** 검증 일시 */
    private LocalDateTime verifiedAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;

    /**
     * CapaActionItem 엔티티를 응답 DTO로 변환합니다.
     * @param item CAPA 조치과제 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static CapaActionItemResponse fromEntity(CapaActionItem item) {
        if (item == null) return null;
        // 조치과제 기본 속성 및 부모 CAPA ID·유형 설명 매핑
        return CapaActionItemResponse.builder()
                .id(item.getId())
                .capaId(item.getCapaRecord() != null ? item.getCapaRecord().getId() : null)
                .actionType(item.getActionType())
                .actionTypeDescription(item.getActionType() != null ? item.getActionType().getDescription() : null)
                .title(item.getTitle())
                .description(item.getDescription())
                .assignedTo(item.getAssignedTo())
                .targetDate(item.getTargetDate())
                .completionDate(item.getCompletionDate())
                .status(item.getStatus())
                .completionNotes(item.getCompletionNotes())
                .verificationNotes(item.getVerificationNotes())
                .verifiedBy(item.getVerifiedBy())
                .verifiedAt(item.getVerifiedAt())
                .createdBy(item.getCreatedBy())
                .createdAt(item.getCreatedAt())
                .build();
    }
}
