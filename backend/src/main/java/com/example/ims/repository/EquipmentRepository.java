package com.example.ims.repository;

import com.example.ims.entity.Equipment;
import com.example.ims.entity.EquipmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 설비·계측기 마스터({@link Equipment}) 데이터 접근 및 교정·예방정비(PM) 알림 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Equipment} (`equipments`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 및 폐기(`DECOMMISSIONED`) 제외 교정/PM 기한 임박·초과 조회, 단일 쿼리 KPI 요약 프로젝션
 */
@Repository
public interface EquipmentRepository extends JpaRepository<Equipment, Long>, JpaSpecificationExecutor<Equipment> {

    /**
     * 설비 코드로 설비·계측기 마스터를 단건 조회합니다.
     *
     * @param equipmentCode 설비 코드
     * @return 설비 정보 (Optional)
     */
    Optional<Equipment> findByEquipmentCode(String equipmentCode);

    /**
     * 지정된 접두사로 시작하는 설비 코드 중 가장 큰(최신) 번호의 설비를 조회합니다.
     *
     * @param prefix 설비 코드 접두사
     * @return 최신 설비 정보 (Optional)
     */
    Optional<Equipment> findTopByEquipmentCodeStartingWithOrderByEquipmentCodeDesc(String prefix);

    /**
     * 삭제되지 않은 전체 설비 목록을 생성일시 최신순으로 조회합니다.
     *
     * @return 생성일시 내림차순 설비 목록
     */
    List<Equipment> findAllByIsDeletedFalseOrderByCreatedAtDesc();

    /**
     * 삭제되지 않은 설비 중 지정된 운용 상태에 해당하는 설비 목록을 조회합니다.
     *
     * @param status 설비 운용 상태
     * @return 해당 상태의 설비 목록
     */
    List<Equipment> findAllByStatusAndIsDeletedFalse(EquipmentStatus status);

    /**
     * 폐기 및 삭제되지 않은 설비 중 차기 교정 기한이 오늘 이전으로 초과된 설비 목록을 기한 오름차순으로 조회합니다.
     *
     * @param today 기준 일자(오늘)
     * @return 교정 기한 초과 설비 목록
     */
    @Query("""
        SELECT e FROM Equipment e
        WHERE e.isDeleted = false
          AND e.nextCalibrationDueDate IS NOT NULL
          AND e.nextCalibrationDueDate < :today
          AND e.status != com.example.ims.entity.EquipmentStatus.DECOMMISSIONED
        ORDER BY e.nextCalibrationDueDate ASC
    """)
    List<Equipment> findOverdueCalibrations(@Param("today") LocalDate today);

    /**
     * 폐기 및 삭제되지 않은 설비 중 교정 기한이 도래 예정(오늘~30일 이내)인 설비 목록을 기한 오름차순으로 조회합니다.
     *
     * @param today 기준 시작일(오늘)
     * @param thirtyDaysLater 기준 종료일(예: 30일 후)
     * @return 교정 기한 임박 설비 목록
     */
    @Query("""
        SELECT e FROM Equipment e
        WHERE e.isDeleted = false
          AND e.nextCalibrationDueDate IS NOT NULL
          AND e.nextCalibrationDueDate >= :today
          AND e.nextCalibrationDueDate <= :thirtyDaysLater
          AND e.status != com.example.ims.entity.EquipmentStatus.DECOMMISSIONED
        ORDER BY e.nextCalibrationDueDate ASC
    """)
    List<Equipment> findDueSoonCalibrations(@Param("today") LocalDate today, @Param("thirtyDaysLater") LocalDate thirtyDaysLater);

    /**
     * 폐기 및 삭제되지 않은 설비 중 차기 예방정비(PM) 기한이 임박하거나 초과된 설비 목록을 기한 오름차순으로 조회합니다.
     *
     * @param thirtyDaysLater 기준 종료일(예: 30일 후)
     * @return PM 기한 임박/초과 설비 목록
     */
    @Query("""
        SELECT e FROM Equipment e
        WHERE e.isDeleted = false
          AND e.nextPmDueDate IS NOT NULL
          AND e.nextPmDueDate <= :thirtyDaysLater
          AND e.status != com.example.ims.entity.EquipmentStatus.DECOMMISSIONED
        ORDER BY e.nextPmDueDate ASC
    """)
    List<Equipment> findDueSoonPm(@Param("thirtyDaysLater") LocalDate thirtyDaysLater);

    /**
     * 설비 상태별 및 교정/PM 기한 임박·초과 건수를 단일 쿼리로 요약 집계합니다.
     *
     * @param today 기준 일자(오늘)
     * @param thirtyDaysLater 임박 기준 일자(예: 30일 후)
     * @return 설비 KPI 요약 프로젝션
     */
    @Query("""
        SELECT
            COUNT(e) AS totalEquipment,
            SUM(CASE WHEN e.status = com.example.ims.entity.EquipmentStatus.OPERATIONAL THEN 1L ELSE 0L END) AS operationalEquipment,
            SUM(CASE WHEN e.status = com.example.ims.entity.EquipmentStatus.UNDER_MAINTENANCE THEN 1L ELSE 0L END) AS maintenanceEquipment,
            SUM(CASE WHEN e.status = com.example.ims.entity.EquipmentStatus.OUT_OF_SERVICE THEN 1L ELSE 0L END) AS outOfServiceEquipment,
            SUM(CASE WHEN e.nextCalibrationDueDate IS NOT NULL AND e.nextCalibrationDueDate < :today AND e.status != com.example.ims.entity.EquipmentStatus.DECOMMISSIONED THEN 1L ELSE 0L END) AS overdueCalibrations,
            SUM(CASE WHEN e.nextCalibrationDueDate IS NOT NULL AND e.nextCalibrationDueDate >= :today AND e.nextCalibrationDueDate <= :thirtyDaysLater AND e.status != com.example.ims.entity.EquipmentStatus.DECOMMISSIONED THEN 1L ELSE 0L END) AS dueSoonCalibrations,
            SUM(CASE WHEN e.nextPmDueDate IS NOT NULL AND e.nextPmDueDate <= :thirtyDaysLater AND e.status != com.example.ims.entity.EquipmentStatus.DECOMMISSIONED THEN 1L ELSE 0L END) AS dueSoonPm
        FROM Equipment e
        WHERE e.isDeleted = false
    """)
    EquipmentKpiProjection getEquipmentKpiSummary(@Param("today") LocalDate today, @Param("thirtyDaysLater") LocalDate thirtyDaysLater);

    /**
     * 설비 대시보드 KPI 집계를 위한 경량 프로젝션 인터페이스입니다.
     */
    interface EquipmentKpiProjection {
        /** @return 전체 활성 설비 수 */
        Long getTotalEquipment();
        /** @return 정상 가동 설비 수 */
        Long getOperationalEquipment();
        /** @return 점검/유지보수 중 설비 수 */
        Long getMaintenanceEquipment();
        /** @return 가동 중단 설비 수 */
        Long getOutOfServiceEquipment();
        /** @return 교정 기한 초과 설비 수 */
        Long getOverdueCalibrations();
        /** @return 교정 기한 임박 설비 수 */
        Long getDueSoonCalibrations();
        /** @return 예방정비(PM) 기한 임박/초과 설비 수 */
        Long getDueSoonPm();
    }

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT equipment_code FROM equipments WHERE equipment_code LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedEquipmentCodes(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
