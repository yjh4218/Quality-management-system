package com.example.ims.dto;

import com.example.ims.entity.ManagementReviewStatus;
import com.example.ims.entity.ManagementReviewType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 경영검토(Management Review) 회의록 및 ISO 13485 12대 입력/3대 출력 등록·수정 요청 DTO
 * [사용 위치] InternalAuditController (/api/eqms/management-reviews) 및 경영검토 모달
 * [주의사항] title, reviewType, reviewDate, chairpersonName, attendees는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ManagementReviewRequest {

    /** 경영검토 안건/제목 (필수) */
    @NotBlank(message = "경영검토 안건/제목은 필수입니다.")
    private String title;

    /** 경영검토 유형 (정기/임시, 필수) */
    @NotNull(message = "경영검토 유형은 필수입니다.")
    private ManagementReviewType reviewType;

    /** 회의 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "회의 일자는 필수입니다.")
    private LocalDate reviewDate;

    /** 주관자(대표이사/품질책임자) 성명 (필수) */
    @NotBlank(message = "주관자(대표이사/품질책임자)는 필수입니다.")
    private String chairpersonName;

    /** 참석자 명단 (필수) */
    @NotBlank(message = "참석자 명단은 필수입니다.")
    private String attendees;

    /** 경영검토 진행 상태 */
    private ManagementReviewStatus status;

    // 12대 입력요소
    /** 입력요소: 내부/외부 심사 결과 요약 */
    private String auditResultsSummary;
    /** 입력요소: 고객 피드백 및 불만 요약 */
    private String customerFeedbackSummary;
    /** 입력요소: 공정 성과 및 제품 적합성 요약 */
    private String processPerformanceSummary;
    /** 입력요소: CAPA 현황 요약 */
    private String capaStatusSummary;
    /** 입력요소: 이전 경영검토 후속조치 결과 */
    private String previousFollowUpSummary;
    /** 입력요소: 규제/법령 변경사항 요약 */
    private String regulatoryChangesSummary;
    /** 입력요소: 개선 권고사항 요약 */
    private String recommendationsSummary;

    // 3대 출력요소
    /** 출력요소: QMS 및 프로세스 효과성 개선 결정사항 */
    private String qmsImprovementDecisions;
    /** 출력요소: 고객 요구사항 관련 제품 개선 결정사항 */
    private String productImprovementDecisions;
    /** 출력요소: 필요 자원(인력/예산/설비) 배분 결정사항 */
    private String resourceAllocationDecisions;

    /** 차기 경영검토 예정일 (YYYY-MM-DD) */
    private LocalDate nextReviewDueDate;
    /** 최종 승인자 성명 */
    private String approvedBy;
    /** 최종 승인 일자 (YYYY-MM-DD) */
    private LocalDate approvedDate;
    /** 회의록 첨부 파일 URL */
    private String minutesFileUrl;
}
