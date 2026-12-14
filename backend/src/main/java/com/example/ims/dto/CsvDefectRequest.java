package com.example.ims.dto;

import com.example.ims.entity.DefectSeverity;
import com.example.ims.entity.DefectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] CSV(컴퓨터화 시스템 밸리데이션) 테스트 결함 등록 및 수정 요청 DTO
 * [사용 위치] CsvValidationController 및 CSV 결함 관리 모달
 * [주의사항] projectId, defectNumber, defectTitle, severity, description은 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvDefectRequest {
    /** 소속 CSV 프로젝트 ID (필수) */
    @NotNull(message = "소속 CSV 프로젝트 ID는 필수입니다.")
    private Long projectId;

    /** 결함 관리번호 (필수) */
    @NotBlank(message = "결함 번호는 필수입니다.")
    private String defectNumber;

    /** 결함 제목 (필수) */
    @NotBlank(message = "결함 제목은 필수입니다.")
    private String defectTitle;

    /** 결함 심각도 (CRITICAL, MAJOR, MINOR 등, 필수) */
    @NotNull(message = "결함 심각도는 필수입니다.")
    private DefectSeverity severity;

    /** 연계 테스트 프로토콜 번호 */
    private String testProtocolNumber;

    /** 결함 세부 설명 (필수) */
    @NotBlank(message = "결함 세부 설명은 필수입니다.")
    private String description;

    /** 결함 근본 원인 */
    private String rootCause;
    /** 시정 조치 내용 */
    private String correctiveAction;
    /** 결함 처리 상태 */
    private DefectStatus status;
    /** 결함 보고자 성명 */
    private String reportedBy;
    /** 결함 보고 일시 */
    private LocalDateTime reportedAt;
    /** 결함 해결자 성명 */
    private String resolvedBy;
    /** 결함 해결 일시 */
    private LocalDateTime resolvedAt;
    /** 위험 수용 시 타당성 근거 */
    private String riskAcceptanceJustification;
}
