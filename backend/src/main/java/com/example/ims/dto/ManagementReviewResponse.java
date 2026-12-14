package com.example.ims.dto;

import com.example.ims.entity.ManagementReview;
import com.example.ims.entity.ManagementReviewStatus;
import com.example.ims.entity.ManagementReviewType;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 경영검토(Management Review) 회의록 조회 응답 DTO
 * [사용 위치] InternalAuditController 및 경영검토 목록·상세 화면
 * [주의사항] fromEntity()에서 유형/상태 Enum 한글 설명 및 감사추적 필드를 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ManagementReviewResponse {

    /** 경영검토 ID */
    private Long id;
    /** 경영검토 관리번호 */
    private String reviewNumber;
    /** 안건/제목 */
    private String title;
    /** 경영검토 유형 열거형 */
    private ManagementReviewType reviewType;
    /** 경영검토 유형 한글 설명 */
    private String reviewTypeDescription;
    /** 회의 일자 (YYYY-MM-DD) */
    private LocalDate reviewDate;
    /** 주관자 성명 */
    private String chairpersonName;
    /** 참석자 명단 */
    private String attendees;
    /** 진행 상태 열거형 */
    private ManagementReviewStatus status;
    /** 진행 상태 한글 설명 */
    private String statusDescription;

    // 12대 입력요소
    /** 심사 결과 요약 */
    private String auditResultsSummary;
    /** 고객 피드백 요약 */
    private String customerFeedbackSummary;
    /** 공정 성과 요약 */
    private String processPerformanceSummary;
    /** CAPA 현황 요약 */
    private String capaStatusSummary;
    /** 이전 후속조치 결과 */
    private String previousFollowUpSummary;
    /** 규제 변경사항 요약 */
    private String regulatoryChangesSummary;
    /** 개선 권고사항 요약 */
    private String recommendationsSummary;

    // 3대 출력요소
    /** QMS 개선 결정사항 */
    private String qmsImprovementDecisions;
    /** 제품 개선 결정사항 */
    private String productImprovementDecisions;
    /** 자원 배분 결정사항 */
    private String resourceAllocationDecisions;

    /** 차기 경영검토 예정일 (YYYY-MM-DD) */
    private LocalDate nextReviewDueDate;
    /** 최종 승인자 */
    private String approvedBy;
    /** 최종 승인일 (YYYY-MM-DD) */
    private LocalDate approvedDate;
    /** 회의록 파일 URL */
    private String minutesFileUrl;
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
     * ManagementReview 엔티티를 응답 DTO로 변환합니다.
     * @param review 경영검토 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static ManagementReviewResponse fromEntity(ManagementReview review) {
        if (review == null) return null;
        // 12대 입력/3대 출력 요소 및 유형·상태 설명 매핑
        return ManagementReviewResponse.builder()
                .id(review.getId())
                .reviewNumber(review.getReviewNumber())
                .title(review.getTitle())
                .reviewType(review.getReviewType())
                .reviewTypeDescription(review.getReviewType() != null ? review.getReviewType().getDescription() : null)
                .reviewDate(review.getReviewDate())
                .chairpersonName(review.getChairpersonName())
                .attendees(review.getAttendees())
                .status(review.getStatus())
                .statusDescription(review.getStatus() != null ? review.getStatus().getDescription() : null)
                .auditResultsSummary(review.getAuditResultsSummary())
                .customerFeedbackSummary(review.getCustomerFeedbackSummary())
                .processPerformanceSummary(review.getProcessPerformanceSummary())
                .capaStatusSummary(review.getCapaStatusSummary())
                .previousFollowUpSummary(review.getPreviousFollowUpSummary())
                .regulatoryChangesSummary(review.getRegulatoryChangesSummary())
                .recommendationsSummary(review.getRecommendationsSummary())
                .qmsImprovementDecisions(review.getQmsImprovementDecisions())
                .productImprovementDecisions(review.getProductImprovementDecisions())
                .resourceAllocationDecisions(review.getResourceAllocationDecisions())
                .nextReviewDueDate(review.getNextReviewDueDate())
                .approvedBy(review.getApprovedBy())
                .approvedDate(review.getApprovedDate())
                .minutesFileUrl(review.getMinutesFileUrl())
                .isDeleted(review.isDeleted())
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .createdBy(review.getCreatedBy())
                .lastModifiedBy(review.getLastModifiedBy())
                .build();
    }
}
