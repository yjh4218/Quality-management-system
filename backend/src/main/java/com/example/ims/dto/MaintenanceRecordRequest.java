package com.example.ims.dto;

import com.example.ims.entity.MaintenanceResult;
import com.example.ims.entity.MaintenanceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * [기능 정의] 설비·계측기 예방보전(PM) 및 수리 이력 등록·수정 요청 DTO
 * [사용 위치] FacilityController (/api/eqms/facility/maintenance) 및 설비 유지보수 모달
 * [주의사항] nextPmDueDate 미입력 시 PREVENTIVE_PM 유형이면 장비의 pmCycleMonths 기준으로 자동 산출
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaintenanceRecordRequest {

    /** 대상 설비 ID (필수) */
    @NotNull(message = "대상 장비 ID는 필수입니다.")
    private Long equipmentId;

    /** 유지보수 구분 (PREVENTIVE_PM, CORRECTIVE_CM 등, 필수) */
    @NotNull(message = "유지보수 구분은 필수입니다.")
    private MaintenanceType maintenanceType;

    /** 작업 수행 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "작업 일자는 필수입니다.")
    private LocalDate maintenanceDate;

    /** 작업자 또는 외부 수리 업체명 (필수) */
    @NotBlank(message = "작업자/업체명은 필수입니다.")
    private String performer;

    /** 소요 비용 (원) */
    private BigDecimal cost;

    /** 작업 결과 판정 (필수) */
    @NotNull(message = "작업 결과는 필수입니다.")
    private MaintenanceResult maintenanceResult;

    /** 교체된 부품 명세 */
    private String partsReplaced;
    /** 설비 비가동 시간 (시간 단위) */
    private BigDecimal downtimeHours;

    /** 작업 상세 내용 (필수) */
    @NotBlank(message = "작업 상세 내용은 필수입니다.")
    private String details;

    /** 작업 확인/검증자 성명 */
    private String verifiedBy;

    /** 차기 PM 예정일 (YYYY-MM-DD, null이고 예방보전 시 자동 계산) */
    // Optional override; if null and type is PREVENTIVE_PM, auto-calculated
    private LocalDate nextPmDueDate;

    /** 비고 */
    private String remarks;
}
