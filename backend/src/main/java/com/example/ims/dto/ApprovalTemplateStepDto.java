package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 전자결재선 템플릿 개별 단계 정의 DTO
 * [사용 위치] ApprovalTemplateDto 하위 단계 구성 및 결재선 빌더
 * [주의사항] assigneeType(ROLE/USER/DEPT/SUBMITTER_MANAGER)에 따라 참조 필드가 달라짐
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalTemplateStepDto {
    /** 템플릿 단계 ID */
    private Long id;
    /** 소속 템플릿 ID */
    private Long templateId;
    /** 단계 순번 */
    private Integer stepOrder;
    /** 단계 유형 (APPROVAL, AGREEMENT, REFERENCE) */
    private String stepType;           // APPROVAL, AGREEMENT, REFERENCE
    /** 결재자 지정 방식 (ROLE, USER, DEPT, SUBMITTER_MANAGER) */
    private String assigneeType;       // ROLE, USER, DEPT, SUBMITTER_MANAGER
    /** 지정 역할명 (DEPARTMENT_HEAD, DEPUTY_HEAD, TEAM_LEAD 등) */
    private String assigneeRole;       // DEPARTMENT_HEAD, DEPUTY_HEAD, TEAM_LEAD, etc.
    /** 지정 부서 ID */
    private Long assigneeDepartmentId;
    /** 지정 부서명 */
    private String assigneeDepartmentName;
    /** 지정 사용자 ID */
    private Long assigneeUserId;
    /** 지정 사용자 성명 */
    private String assigneeUserName;
    /** 조건부 결재 규칙 JSON 문자열 */
    private String conditionJson;
    /** 필수 결재 단계 여부 */
    private Boolean isRequired;
}
