package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 전자결재 승인/반려/회수 처리 요청 DTO
 * [사용 위치] ApprovalController (/api/approvals/{id}/approve, reject, recall) 및 결재 상세 드로어
 * [주의사항] 반려 시 사유(comment) 입력 권장
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalActionRequestDto {
    /** 결재 처리 의견 또는 반려 사유 */
    private String comment;
}
