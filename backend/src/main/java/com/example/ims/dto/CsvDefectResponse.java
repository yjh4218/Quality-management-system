package com.example.ims.dto;

import com.example.ims.entity.DefectSeverity;
import com.example.ims.entity.DefectStatus;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] CSV(컴퓨터화 시스템 밸리데이션) 결함 이력 조회 응답 DTO
 * [사용 위치] CsvValidationController 및 CSV 결함 목록 그리드
 * [주의사항] severityDescription, statusDescription은 Enum 한글 설명 필드
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvDefectResponse {
    /** 결함 레코드 ID */
    private Long id;
    /** 소속 CSV 프로젝트 ID */
    private Long projectId;
    /** 소속 CSV 프로젝트 코드 */
    private String projectCode;
    /** 결함 관리번호 */
    private String defectNumber;
    /** 결함 제목 */
    private String defectTitle;
    /** 결함 심각도 열거형 */
    private DefectSeverity severity;
    /** 결함 심각도 한글 설명 */
    private String severityDescription;
    /** 연계 테스트 프로토콜 번호 */
    private String testProtocolNumber;
    /** 결함 세부 설명 */
    private String description;
    /** 근본 원인 */
    private String rootCause;
    /** 시정 조치 내용 */
    private String correctiveAction;
    /** 결함 상태 열거형 */
    private DefectStatus status;
    /** 결함 상태 한글 설명 */
    private String statusDescription;
    /** 보고자 */
    private String reportedBy;
    /** 보고 일시 */
    private LocalDateTime reportedAt;
    /** 해결자 */
    private String resolvedBy;
    /** 해결 일시 */
    private LocalDateTime resolvedAt;
    /** 위험 수용 근거 */
    private String riskAcceptanceJustification;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
}
