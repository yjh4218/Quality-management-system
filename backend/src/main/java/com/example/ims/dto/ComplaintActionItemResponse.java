package com.example.ims.dto;

import com.example.ims.entity.ComplaintActionItem;
import com.example.ims.entity.ComplaintActionType;
import com.example.ims.entity.NcrActionStatus;
import com.example.ims.entity.VerificationResult;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 고객 불만·안전성 평가 후속 조치과제 조회 응답 DTO
 * [사용 위치] ComplaintSafetyResponse 하위 actionItems 및 불만 안전성 평가 상세 화면
 * [주의사항] from()에서 연관 평가 ID 및 조치 유형 라벨을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintActionItemResponse {

    /** 조치과제 ID */
    private Long id;
    /** 소속 안전성 평가 ID */
    private Long evaluationId;
    /** 조치과제 관리번호 */
    private String actionItemNumber;
    /** 조치 유형 열거형 */
    private ComplaintActionType actionType;
    /** 조치 유형 라벨 */
    private String actionTypeDescription;
    /** 조치 제목 */
    private String title;
    /** 조치 상세 내용 */
    private String description;
    /** 담당자 성명 */
    private String assigneeName;
    /** 담당자 소속 부서 */
    private String assigneeDept;
    /** 완료 예정일 (YYYY-MM-DD) */
    private LocalDate dueDate;
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate completedDate;
    /** 진행 상태 열거형 */
    private NcrActionStatus status;
    /** 조치 결과 요약 */
    private String actionResult;
    /** 검증자 성명 */
    private String verifiedBy;
    /** 검증 일시 */
    private LocalDateTime verifiedAt;
    /** 검증 판정 결과 */
    private VerificationResult verificationResult;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;

    /**
     * ComplaintActionItem 엔티티를 응답 DTO로 변환합니다.
     * @param item 불만 후속 조치과제 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static ComplaintActionItemResponse from(ComplaintActionItem item) {
        if (item == null) return null;
        // 조치과제 기본 속성 및 연관 평가 ID·유형 라벨 매핑
        return ComplaintActionItemResponse.builder()
                .id(item.getId())
                .evaluationId(item.getEvaluation() != null ? item.getEvaluation().getId() : null)
                .actionItemNumber(item.getActionItemNumber())
                .actionType(item.getActionType())
                .actionTypeDescription(item.getActionType() != null ? item.getActionType().getLabel() : "")
                .title(item.getTitle())
                .description(item.getDescription())
                .assigneeName(item.getAssigneeName())
                .assigneeDept(item.getAssigneeDept())
                .dueDate(item.getDueDate())
                .completedDate(item.getCompletedDate())
                .status(item.getStatus())
                .actionResult(item.getActionResult())
                .verifiedBy(item.getVerifiedBy())
                .verifiedAt(item.getVerifiedAt())
                .verificationResult(item.getVerificationResult())
                .createdAt(item.getCreatedAt())
                .updatedAt(item.getUpdatedAt())
                .build();
    }
}
