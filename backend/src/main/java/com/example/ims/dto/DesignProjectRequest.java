package com.example.ims.dto;

import com.example.ims.entity.DesignPhase;
import com.example.ims.entity.DesignProjectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * [기능 정의] 의료기기 설계개발 프로젝트 및 DHF(설계이력파일) 등록/수정 요청 DTO
 * [사용 위치] DesignControlController (/api/eqms/design-controls) 및 설계개발 프로젝트 모달
 * [주의사항] projectName, targetDeviceName, projectLeader, department, startDate, targetCompletionDate 필수
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignProjectRequest {

    /** 프로젝트 코드 (미입력 시 서버 자동 채번) */
    private String projectCode;

    /** 프로젝트 명칭 (필수) */
    @NotBlank(message = "프로젝트 명칭은 필수입니다.")
    private String projectName;

    /** 연계 의료기기 품목 ID (선택) */
    private Long medicalDeviceId;

    /** 대상 의료기기 명칭 (필수) */
    @NotBlank(message = "대상 의료기기 명칭은 필수입니다.")
    private String targetDeviceName;

    /** 의료기기 등급 분류 (1~4등급 등) */
    private String deviceClassification;

    /** 프로젝트 책임자(PL) 성명 (필수) */
    @NotBlank(message = "책임자는 필수입니다.")
    private String projectLeader;

    /** 주관 부서명 (필수) */
    @NotBlank(message = "담당 부서는 필수입니다.")
    private String department;

    /** 프로젝트 시작일 (YYYY-MM-DD, 필수) */
    @NotNull(message = "시작일은 필수입니다.")
    private LocalDate startDate;

    /** 목표 완료일 (YYYY-MM-DD, 필수) */
    @NotNull(message = "목표 완료일은 필수입니다.")
    private LocalDate targetCompletionDate;

    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate actualCompletionDate;

    /** 현재 설계개발 단계 */
    private DesignPhase currentPhase;

    /** 프로젝트 진행 상태 */
    private DesignProjectStatus status;

    /** 설계이력파일(DHF) 번호 */
    private String dhfNumber;

    /** DHF 상태 (OPEN, FROZEN 등) */
    private String dhfStatus;

    /** 연계 ISO 14971 위험평가 ID */
    private Long riskAssessmentId;

    /** 프로젝트 상세 설명 */
    private String description;
}
