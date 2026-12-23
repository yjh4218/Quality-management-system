package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 전자결재 상신(기안) 요청 DTO
 * [사용 위치] ApprovalController (POST /api/approvals/submit) 및 결재 상신 모달
 * [주의사항] docTypeCode 기준으로 기본 결재선 템플릿을 조회하며 adhoc* ID 목록으로 추가 결재선 지정 가능
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalSubmitRequestDto {
    /** 문서 유형 코드 */
    private String docTypeCode;
    /** 연계 원본 레코드 ID */
    private Long sourceRecordId;
    /** 참조 도메인 유형 */
    private String referenceType;
    /** 참조 도메인 레코드 ID */
    private Long referenceId;
    /** 결재 문서 제목 */
    private String title;
    /** 재상신 시 이전 결재 문서 ID */
    private Long parentDocumentId;
    /** 상신 의견 */
    private String comment;
    /** 결재 본문 내용 */
    private String content;
    /** 문서 보존 기한 */
    private String retentionPeriod;
    /** 수동 추가 결재자 사용자 ID 목록 */
    private List<Long> adhocApproverUserIds;
    /** 수동 추가 합의자 사용자 ID 목록 */
    private List<Long> adhocConsensusUserIds;
    /** 수동 추가 참조자 사용자 ID 목록 */
    private List<Long> adhocReferenceUserIds;
    /** 상신자 부서의 본부장 결재를 마지막 단계로 추가 (기본 미선택) */
    private Boolean addDivisionHead;
}
