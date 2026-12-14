package com.example.ims.dto;

import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] CSV 운영 이관(Go-Live) 승인 헌장 조회 응답 DTO
 * [사용 위치] CsvValidationController 및 CSV Go-Live 승인 상세 카드
 * [주의사항] isFullySigned가 true여야 3자 전자서명이 모두 완료된 상태
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvGoLiveResponse {
    /** Go-Live 승인 레코드 ID */
    private Long id;
    /** 소속 CSV 프로젝트 ID */
    private Long projectId;
    /** 소속 CSV 프로젝트 코드 */
    private String projectCode;
    /** 소속 CSV 프로젝트명 */
    private String projectName;
    /** 릴리즈 버전 */
    private String releaseVersion;
    /** 승인 헌장 명칭 */
    private String approvalTitle;
    /** 시스템 관리자 성명 */
    private String systemOwnerName;
    /** 시스템 관리자 서명 일시 */
    private LocalDateTime systemOwnerSignedAt;
    /** 시스템 관리자 전자서명 번호 */
    private String systemOwnerSignatureNumber;
    /** 품질관리 책임자 성명 */
    private String qaLeadName;
    /** 품질관리 책임자 서명 일시 */
    private LocalDateTime qaLeadSignedAt;
    /** 품질관리 책임자 전자서명 번호 */
    private String qaLeadSignatureNumber;
    /** 최고경영자 성명 */
    private String executiveName;
    /** 최고경영자 서명 일시 */
    private LocalDateTime executiveSignedAt;
    /** 최고경영자 전자서명 번호 */
    private String executiveSignatureNumber;
    /** 최종 승인 상태 */
    private String finalApprovalStatus;
    /** 운영 이관 일자 (YYYY-MM-DD) */
    private LocalDate goLiveDate;
    /** 비상 복구 계획 */
    private String contingencyPlan;
    /** 승인 비고 */
    private String authorizedNotes;
    /** 3자 전자서명 완료 여부 */
    private Boolean isFullySigned;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
}
