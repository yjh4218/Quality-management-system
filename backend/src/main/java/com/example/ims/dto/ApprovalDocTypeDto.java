package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 전자결재 문서 양식(유형) 정보 응답/요청 DTO
 * [사용 위치] ApprovalDocTypeController (/api/approval-doc-types) 및 결재 양식 관리 화면
 * [주의사항] code는 결재선 템플릿 매핑용 고유 식별 코드
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalDocTypeDto {
    /** 문서 유형 ID */
    private Long id;
    /** 문서 유형 고유 코드 (예: PACKAGING_SPEC, CHANGE_CONTROL) */
    private String code;
    /** 문서 유형 표시 명칭 */
    private String name;
    /** 연계 원본 테이블명 */
    private String sourceTable;
    /** 연계 프론트엔드 화면 키 */
    private String sourceScreen;
    /** 사용 활성 여부 */
    private Boolean isActive;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 현재 적용 중인 결재선 템플릿 존재 여부 */
    private Boolean hasCurrentTemplate;
}
