package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 전자결재 문서 단건 상세 조회 응답 DTO
 * [사용 위치] ApprovalController (/api/approvals/{id}) 및 ApprovalDetailDrawer
 * [주의사항] 현재 로그인 사용자 기준 canApprove/canReject/canRecall/canResubmit 권한 플래그 포함
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalDocumentDetailDto {
    /** 결재 문서 ID */
    private Long id;
    /** 문서 유형 ID */
    private Long docTypeId;
    /** 문서 유형 코드 */
    private String docTypeCode;
    /** 문서 유형명 */
    private String docTypeName;
    /** 연계 원본 레코드 ID */
    private Long sourceRecordId;
    /** 참조 도메인 유형 */
    private String referenceType;
    /** 참조 도메인 레코드 ID */
    private Long referenceId;
    /** 원본 문서 요약 메타데이터 맵 */
    private java.util.Map<String, Object> sourceMetadata;
    /** 적용된 결재선 템플릿 ID */
    private Long templateId;
    /** 결재 문서 제목 */
    private String title;
    /** 결재 진행 상태 (PENDING, IN_PROGRESS, APPROVED, REJECTED, RECALLED) */
    private String status;
    /** 기안자 사용자 ID */
    private Long submittedById;
    /** 기안자 로그인 아이디 */
    private String submittedByUsername;
    /** 기안자 성명 */
    private String submittedByName;
    /** 기안자 소속 부서 */
    private String submittedByDepartment;
    /** 기안자 소속 회사명 */
    private String submittedByCompanyName;
    /** 상신 일시 */
    private LocalDateTime submittedAt;
    /** 최종 결재 완료/반려 일시 */
    private LocalDateTime completedAt;
    /** 재상신 시 이전 원결재 문서 ID */
    private Long parentDocumentId;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 결재 단계별 인스턴스 목록 */
    private List<ApprovalStepInstanceDto> steps;
    /** 결재 처리 이력 로그 목록 */
    private List<ApprovalHistoryLogDto> historyLogs;
    /** 현재 사용자의 승인 가능 여부 */
    private Boolean canApprove;
    /** 현재 사용자의 반려 가능 여부 */
    private Boolean canReject;
    /** 현재 사용자의 회수 가능 여부 */
    private Boolean canRecall;
    /** 현재 사용자의 재상신 가능 여부 */
    private Boolean canResubmit;
    /** 결재 본문 내용 */
    private String content;
    /** 문서 보존 기한 */
    private String retentionPeriod;
}
