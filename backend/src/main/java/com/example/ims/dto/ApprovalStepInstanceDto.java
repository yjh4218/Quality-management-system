package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 전자결재 단계별 결재선 인스턴스 응답 DTO
 * [사용 위치] ApprovalDocumentDetailDto 결재선 진행 현황 표시
 * [주의사항] isAdhoc가 true이면 기안 시 수동 추가된 결재자
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalStepInstanceDto {
    /** 결재 단계 인스턴스 ID */
    private Long id;
    /** 결재 문서 ID */
    private Long documentId;
    /** 결재 순번 (1부터 순차 진행) */
    private Integer stepOrder;
    /** 단계 유형 (APPROVAL, AGREEMENT, REFERENCE) */
    private String stepType;
    /** 지정 결재자 사용자 ID */
    private Long assigneeUserId;
    /** 지정 결재자 로그인 아이디 */
    private String assigneeUsername;
    /** 지정 결재자 성명 */
    private String assigneeUserName;
    /** 지정 결재자 부서명 */
    private String assigneeDepartment;
    /** 지정 결재자 직위 */
    private String assigneePosition;
    /** 지정 결재자 회사명 */
    private String assigneeCompanyName;
    /** 수동 지정(Ad-hoc) 결재자 여부 */
    private Boolean isAdhoc;
    /** 단계 처리 상태 (WAITING, PENDING, APPROVED, REJECTED, SKIPPED) */
    private String status;
    /** 결재 의견 */
    private String comment;
    /** 결재 처리 일시 */
    private LocalDateTime processedAt;
    /** 결재자 열람 일시 */
    private LocalDateTime readAt;

    // Lombok 은 대소문자만 다른 이름의 접근자를 하나만 만들어 assigneeUserName 가 응답에서 빠졌다. 둘 다 직접 선언한다.
    public String getAssigneeUsername() {
        return assigneeUsername;
    }

    public String getAssigneeUserName() {
        return assigneeUserName;
    }
}
