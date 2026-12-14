package com.example.ims.dto;

import com.example.ims.entity.Equipment;
import com.example.ims.entity.EquipmentCategory;
import com.example.ims.entity.EquipmentCriticality;
import com.example.ims.entity.EquipmentStatus;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 설비·계측기 마스터 조회 및 교정/PM 기한 임박 파생 플래그 응답 DTO
 * [사용 위치] FacilityController 및 설비·계측기 관리 그리드
 * [주의사항] fromEntity()에서 기준일(today)과 30일 후(thirtyDaysLater)를 비교해 지연/임박 여부 산출
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentResponse {

    /** 설비 ID */
    private Long id;
    /** 설비 고유 관리코드 */
    private String equipmentCode;
    /** 설비/계측기 명칭 */
    private String equipmentName;
    /** 장비 분류 열거형 */
    private EquipmentCategory category;
    /** 장비 분류 한글 설명 */
    private String categoryDescription;
    /** 모델명 */
    private String modelNumber;
    /** 일련번호 */
    private String serialNumber;
    /** 제조사 */
    private String manufacturer;
    /** 공급업체 */
    private String supplier;
    /** 설치 일자 (YYYY-MM-DD) */
    private LocalDate installationDate;
    /** 설치 위치 */
    private String installationLocation;
    /** 관리 부서 */
    private String department;
    /** 관리 담당자 */
    private String managerName;
    /** 장비 상태 열거형 */
    private EquipmentStatus status;
    /** 장비 상태 한글 설명 */
    private String statusDescription;
    /** 검교정 주기 (개월) */
    private Integer calibrationCycleMonths;
    /** 최종 검교정일 (YYYY-MM-DD) */
    private LocalDate lastCalibrationDate;
    /** 차기 검교정 예정일 (YYYY-MM-DD) */
    private LocalDate nextCalibrationDueDate;
    /** PM 주기 (개월) */
    private Integer pmCycleMonths;
    /** 최종 PM 수행일 (YYYY-MM-DD) */
    private LocalDate lastPmDate;
    /** 차기 PM 예정일 (YYYY-MM-DD) */
    private LocalDate nextPmDueDate;
    /** 관리 중요도 열거형 */
    private EquipmentCriticality criticality;
    /** 관리 중요도 한글 설명 */
    private String criticalityDescription;
    /** 장비 사양 */
    private String specifications;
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

    // Derived flags for UI
    /** 검교정 기한 초과 여부 (UI 강조용) */
    private Boolean isCalibrationOverdue;
    /** 검교정 30일 이내 도래 여부 (UI 강조용) */
    private Boolean isCalibrationDueSoon;
    /** PM 30일 이내 도래 여부 (UI 강조용) */
    private Boolean isPmDueSoon;

    /**
     * Equipment 엔티티를 응답 DTO로 변환하며 교정/PM 임박 플래그를 산출합니다.
     * @param e 설비 엔티티
     * @param today 기준 오늘 날짜
     * @param thirtyDaysLater 임박 판단 기준일(오늘 + 30일)
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static EquipmentResponse fromEntity(Equipment e, LocalDate today, LocalDate thirtyDaysLater) {
        if (e == null) return null;

        // 1. 검교정 기한 초과, 30일 이내 임박 및 PM 도래 여부 계산
        boolean calOverdue = e.getNextCalibrationDueDate() != null && e.getNextCalibrationDueDate().isBefore(today);
        boolean calDueSoon = e.getNextCalibrationDueDate() != null &&
                !e.getNextCalibrationDueDate().isBefore(today) &&
                !e.getNextCalibrationDueDate().isAfter(thirtyDaysLater);
        boolean pmDue = e.getNextPmDueDate() != null && !e.getNextPmDueDate().isAfter(thirtyDaysLater);

        // 2. 기본 정보, Enum 설명 및 UI 강조 플래그 매핑
        return EquipmentResponse.builder()
                .id(e.getId())
                .equipmentCode(e.getEquipmentCode())
                .equipmentName(e.getEquipmentName())
                .category(e.getCategory())
                .categoryDescription(e.getCategory() != null ? e.getCategory().getDescription() : null)
                .modelNumber(e.getModelNumber())
                .serialNumber(e.getSerialNumber())
                .manufacturer(e.getManufacturer())
                .supplier(e.getSupplier())
                .installationDate(e.getInstallationDate())
                .installationLocation(e.getInstallationLocation())
                .department(e.getDepartment())
                .managerName(e.getManagerName())
                .status(e.getStatus())
                .statusDescription(e.getStatus() != null ? e.getStatus().getDescription() : null)
                .calibrationCycleMonths(e.getCalibrationCycleMonths())
                .lastCalibrationDate(e.getLastCalibrationDate())
                .nextCalibrationDueDate(e.getNextCalibrationDueDate())
                .pmCycleMonths(e.getPmCycleMonths())
                .lastPmDate(e.getLastPmDate())
                .nextPmDueDate(e.getNextPmDueDate())
                .criticality(e.getCriticality())
                .criticalityDescription(e.getCriticality() != null ? e.getCriticality().getDescription() : null)
                .specifications(e.getSpecifications())
                .remarks(e.getRemarks())
                .isDeleted(e.getIsDeleted())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .createdBy(e.getCreatedBy())
                .lastModifiedBy(e.getLastModifiedBy())
                .isCalibrationOverdue(calOverdue)
                .isCalibrationDueSoon(calDueSoon)
                .isPmDueSoon(pmDue)
                .build();
    }
}
