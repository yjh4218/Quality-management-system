package com.example.ims.dto;

import com.example.ims.entity.EquipmentCategory;
import com.example.ims.entity.EquipmentCriticality;
import com.example.ims.entity.EquipmentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 제조설비·시험장비·계측기 마스터 등록 및 수정 요청 DTO
 * [사용 위치] FacilityController (/api/eqms/facility/equipment) 및 설비 등록/수정 모달
 * [주의사항] 교정주기(calibrationCycleMonths)와 예방보전주기(pmCycleMonths)는 개월 단위 정수
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentRequest {

    /** 설비/계측기 명칭 (필수) */
    @NotBlank(message = "장비명은 필수입니다.")
    private String equipmentName;

    /** 장비 분류 (제조설비/시험계측기/유틸리티 등, 필수) */
    @NotNull(message = "장비 분류는 필수입니다.")
    private EquipmentCategory category;

    /** 모델명 */
    private String modelNumber;
    /** 제조 일련번호 (S/N) */
    private String serialNumber;
    /** 장비 제조사 */
    private String manufacturer;
    /** 장비 공급업체 */
    private String supplier;

    /** 설치/도입 일자 (YYYY-MM-DD) */
    private LocalDate installationDate;
    /** 설치 위치 (작업실/실험실 등) */
    private String installationLocation;
    /** 관리 부서명 */
    private String department;
    /** 관리 담당자 성명 */
    private String managerName;

    /** 장비 운영 상태 (필수) */
    @NotNull(message = "장비 상태는 필수입니다.")
    private EquipmentStatus status;

    /** 검교정 주기 (개월) */
    private Integer calibrationCycleMonths;
    /** 최종 검교정 일자 (YYYY-MM-DD) */
    private LocalDate lastCalibrationDate;
    /** 차기 검교정 예정일 (YYYY-MM-DD) */
    private LocalDate nextCalibrationDueDate;

    /** 예방보전(PM) 주기 (개월) */
    private Integer pmCycleMonths;
    /** 최종 PM 수행일 (YYYY-MM-DD) */
    private LocalDate lastPmDate;
    /** 차기 PM 예정일 (YYYY-MM-DD) */
    private LocalDate nextPmDueDate;

    /** GMP 관리 중요도 등급 (필수) */
    @NotNull(message = "관리 중요도는 필수입니다.")
    private EquipmentCriticality criticality;

    /** 장비 주요 사양 */
    private String specifications;
    /** 비고 */
    private String remarks;
}
