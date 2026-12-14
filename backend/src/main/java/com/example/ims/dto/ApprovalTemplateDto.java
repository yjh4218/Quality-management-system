package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 전자결재선 템플릿(버전별 단계 구성 포함) DTO
 * [사용 위치] ApprovalTemplateController (/api/approval-templates) 및 결재선 빌더 화면
 * [주의사항] isCurrent가 true인 버전만 신규 상신 시 적용됨
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalTemplateDto {
    /** 결재선 템플릿 ID */
    private Long id;
    /** 문서 유형 ID */
    private Long docTypeId;
    /** 문서 유형 코드 */
    private String docTypeCode;
    /** 문서 유형명 */
    private String docTypeName;
    /** 템플릿 버전 번호 */
    private Integer version;
    /** 현재 활성 버전 여부 */
    private Boolean isCurrent;
    /** 생성자 사용자 ID */
    private Long createdById;
    /** 생성자 성명 */
    private String createdByName;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 템플릿에 포함된 결재 단계 목록 */
    private List<ApprovalTemplateStepDto> steps;
}
