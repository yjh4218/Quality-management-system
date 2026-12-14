package com.example.ims.dto;

import com.example.ims.entity.MaintenanceRecord;
import com.example.ims.entity.MaintenanceResult;
import com.example.ims.entity.MaintenanceType;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 설비·계측기 유지보수(PM/CM) 이력 조회 응답 DTO
 * [사용 위치] FacilityController 및 설비 유지보수 이력 그리드
 * [주의사항] fromEntity()에서 연관 Equipment 정보 및 Enum 한글 설명을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaintenanceRecordResponse {

    /** 유지보수 이력 ID */
    private Long id;
    /** 유지보수 관리번호 */
    private String maintenanceNumber;
    /** 대상 설비 ID */
    private Long equipmentId;
    /** 설비 관리코드 */
    private String equipmentCode;
    /** 설비 명칭 */
    private String equipmentName;
    /** 설치 위치 */
    private String installationLocation;
    /** 유지보수 구분 열거형 */
    private MaintenanceType maintenanceType;
    /** 유지보수 구분 한글 설명 */
    private String maintenanceTypeDescription;
    /** 작업 일자 (YYYY-MM-DD) */
    private LocalDate maintenanceDate;
    /** 작업자/업체명 */
    private String performer;
    /** 소요 비용 (원) */
    private BigDecimal cost;
    /** 작업 결과 열거형 */
    private MaintenanceResult maintenanceResult;
    /** 작업 결과 한글 설명 */
    private String maintenanceResultDescription;
    /** 교체 부품 내역 */
    private String partsReplaced;
    /** 비가동 시간 (시간) */
    private BigDecimal downtimeHours;
    /** 작업 상세 내용 */
    private String details;
    /** 확인자 성명 */
    private String verifiedBy;
    /** 차기 PM 예정일 (YYYY-MM-DD) */
    private LocalDate nextPmDueDate;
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
     * MaintenanceRecord 엔티티를 응답 DTO로 변환합니다.
     * @param m 유지보수 이력 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static MaintenanceRecordResponse fromEntity(MaintenanceRecord m) {
        if (m == null) return null;

        // 설비 기본 정보, 유지보수 구분/결과 설명 및 감사추적 필드 매핑
        return MaintenanceRecordResponse.builder()
                .id(m.getId())
                .maintenanceNumber(m.getMaintenanceNumber())
                .equipmentId(m.getEquipment() != null ? m.getEquipment().getId() : null)
                .equipmentCode(m.getEquipment() != null ? m.getEquipment().getEquipmentCode() : null)
                .equipmentName(m.getEquipment() != null ? m.getEquipment().getEquipmentName() : null)
                .installationLocation(m.getEquipment() != null ? m.getEquipment().getInstallationLocation() : null)
                .maintenanceType(m.getMaintenanceType())
                .maintenanceTypeDescription(m.getMaintenanceType() != null ? m.getMaintenanceType().getDescription() : null)
                .maintenanceDate(m.getMaintenanceDate())
                .performer(m.getPerformer())
                .cost(m.getCost())
                .maintenanceResult(m.getMaintenanceResult())
                .maintenanceResultDescription(m.getMaintenanceResult() != null ? m.getMaintenanceResult().getDescription() : null)
                .partsReplaced(m.getPartsReplaced())
                .downtimeHours(m.getDowntimeHours())
                .details(m.getDetails())
                .verifiedBy(m.getVerifiedBy())
                .nextPmDueDate(m.getNextPmDueDate())
                .remarks(m.getRemarks())
                .isDeleted(m.getIsDeleted())
                .createdAt(m.getCreatedAt())
                .updatedAt(m.getUpdatedAt())
                .createdBy(m.getCreatedBy())
                .lastModifiedBy(m.getLastModifiedBy())
                .build();
    }
}
