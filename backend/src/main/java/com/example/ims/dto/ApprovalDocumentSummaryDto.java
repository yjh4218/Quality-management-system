package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 전자결재 문서 목록 조회용 요약 응답 DTO
 * [사용 위치] ApprovalController (/api/approvals/inbox, /outbox) 및 전자결재함 그리드
 * [주의사항] isRead는 현재 사용자 기준 읽음 상태 플래그
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalDocumentSummaryDto {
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
    /** 결재 문서 제목 */
    private String title;
    /** 결재 진행 상태 */
    private String status;
    /** 기안자 사용자 ID */
    private Long submittedById;
    /** 기안자 로그인 아이디 */
    private String submittedByUsername;
    /** 기안자 성명 */
    private String submittedByName;
    /** 기안자 소속 회사명 */
    private String submittedByCompanyName;
    /** 상신 일시 */
    private LocalDateTime submittedAt;
    /** 최종 완료 일시 */
    private LocalDateTime completedAt;
    /** 재상신 원문서 ID */
    private Long parentDocumentId;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 현재 대기 중인 결재 순번 */
    private Integer currentStepOrder;
    /** 현재 결재 대기 담당자 성명 목록 */
    private List<String> currentAssigneeNames;
    /** 현재 사용자 읽음 여부 (기본값: false) */
    @Builder.Default
    private Boolean isRead = false;
}
