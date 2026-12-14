package com.example.ims.dto;

import com.example.ims.entity.CalibrationAgencyType;
import com.example.ims.entity.CalibrationResult;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 설비·계측기 검교정 실적 등록 및 수정 요청 DTO
 * [사용 위치] FacilityController 및 설비·계측기 검교정 입력 모달
 * [주의사항] nextCalibrationDueDate 미입력 시 장비의 calibrationCycleMonths 기준으로 자동 산출됨
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalibrationRecordRequest {

    /** 대상 설비/계측기 ID (필수) */
    @NotNull(message = "대상 장비 ID는 필수입니다.")
    private Long equipmentId;

    /** 교정 수행 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "교정 일자는 필수입니다.")
    private LocalDate calibrationDate;

    /** 교정 기관 분류 (사내교정/공인외부교정 등, 필수) */
    @NotNull(message = "교정 기관 분류는 필수입니다.")
    private CalibrationAgencyType agencyType;

    /** 교정 기관명 */
    private String agencyName;
    /** 교정 성적서 번호 */
    private String certificateNumber;
    /** 교정 성적서 첨부 파일 URL */
    private String certificateFileUrl;

    /** 교정 판정 결과 (적합/부적합 등, 필수) */
    @NotNull(message = "교정 판정 결과는 필수입니다.")
    private CalibrationResult result;

    /** 허용 오차 기준 */
    private String toleranceStandard;
    /** 측정 최대 편차 */
    private String maxDeviation;
    /** 교정 수행자 성명 */
    private String calibratedBy;
    /** 검토/확인자 성명 */
    private String verifiedBy;
    /** 검토 확인 일자 (YYYY-MM-DD) */
    private LocalDate verificationDate;

    /** 부적합 시 제품 영향성 평가 필요 여부 */
    private Boolean impactAssessmentRequired;
    /** 영향성 평가 상세 내용 */
    private String impactAssessmentNotes;

    /** 차기 교정 예정일 (YYYY-MM-DD, null이면 장비 주기 기반 자동 계산) */
    // Optional override; if null, will be auto-calculated using equipment's calibrationCycleMonths
    private LocalDate nextCalibrationDueDate;

    /** 비고 */
    private String remarks;
}
