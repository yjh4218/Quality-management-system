package com.example.ims.dto;

import com.example.ims.entity.CalibrationAgencyType;
import com.example.ims.entity.CalibrationRecord;
import com.example.ims.entity.CalibrationResult;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 설비·계측기 검교정 이력 조회 응답 DTO
 * [사용 위치] FacilityController 및 검교정 이력 조회 그리드
 * [주의사항] fromEntity()에서 연관 Equipment 정보 및 Enum 설명을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalibrationRecordResponse {

    /** 검교정 이력 ID */
    private Long id;
    /** 교정 관리번호 */
    private String calibrationNumber;
    /** 대상 설비 ID */
    private Long equipmentId;
    /** 설비 관리코드 */
    private String equipmentCode;
    /** 설비/계측기명 */
    private String equipmentName;
    /** 설치 위치 */
    private String installationLocation;
    /** 교정 수행 일자 (YYYY-MM-DD) */
    private LocalDate calibrationDate;
    /** 교정 기관 분류 열거형 */
    private CalibrationAgencyType agencyType;
    /** 교정 기관 분류 설명 */
    private String agencyTypeDescription;
    /** 교정 기관명 */
    private String agencyName;
    /** 교정 성적서 번호 */
    private String certificateNumber;
    /** 교정 성적서 파일 URL */
    private String certificateFileUrl;
    /** 교정 판정 결과 열거형 */
    private CalibrationResult result;
    /** 교정 판정 결과 설명 */
    private String resultDescription;
    /** 허용 오차 기준 */
    private String toleranceStandard;
    /** 측정 최대 편차 */
    private String maxDeviation;
    /** 교정자 성명 */
    private String calibratedBy;
    /** 확인자 성명 */
    private String verifiedBy;
    /** 확인 일자 (YYYY-MM-DD) */
    private LocalDate verificationDate;
    /** 영향성 평가 필요 여부 */
    private Boolean impactAssessmentRequired;
    /** 영향성 평가 내용 */
    private String impactAssessmentNotes;
    /** 차기 교정 예정일 (YYYY-MM-DD) */
    private LocalDate nextCalibrationDueDate;
    /** 비고 */
    private String remarks;
    /** 소프트 삭제 여부 */
    private Boolean isDeleted;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 최종 수정자 아이디 */
    private String lastModifiedBy;

    /**
     * CalibrationRecord 엔티티를 응답 DTO로 변환합니다.
     * @param c 검교정 이력 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static CalibrationRecordResponse fromEntity(CalibrationRecord c) {
        if (c == null) return null;

        // 설비 기본 정보, 기관/결과 Enum 설명 및 감사 필드 매핑
        return CalibrationRecordResponse.builder()
                .id(c.getId())
                .calibrationNumber(c.getCalibrationNumber())
                .equipmentId(c.getEquipment() != null ? c.getEquipment().getId() : null)
                .equipmentCode(c.getEquipment() != null ? c.getEquipment().getEquipmentCode() : null)
                .equipmentName(c.getEquipment() != null ? c.getEquipment().getEquipmentName() : null)
                .installationLocation(c.getEquipment() != null ? c.getEquipment().getInstallationLocation() : null)
                .calibrationDate(c.getCalibrationDate())
                .agencyType(c.getAgencyType())
                .agencyTypeDescription(c.getAgencyType() != null ? c.getAgencyType().getDescription() : null)
                .agencyName(c.getAgencyName())
                .certificateNumber(c.getCertificateNumber())
                .certificateFileUrl(c.getCertificateFileUrl())
                .result(c.getResult())
                .resultDescription(c.getResult() != null ? c.getResult().getDescription() : null)
                .toleranceStandard(c.getToleranceStandard())
                .maxDeviation(c.getMaxDeviation())
                .calibratedBy(c.getCalibratedBy())
                .verifiedBy(c.getVerifiedBy())
                .verificationDate(c.getVerificationDate())
                .impactAssessmentRequired(c.getImpactAssessmentRequired())
                .impactAssessmentNotes(c.getImpactAssessmentNotes())
                .nextCalibrationDueDate(c.getNextCalibrationDueDate())
                .remarks(c.getRemarks())
                .isDeleted(c.getIsDeleted())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .createdBy(c.getCreatedBy())
                .lastModifiedBy(c.getLastModifiedBy())
                .build();
    }
}
