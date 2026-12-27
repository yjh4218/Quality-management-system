package com.example.ims.repository;

import com.example.ims.entity.MaintenanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 설비 예방정비(PM)·수리 이력({@link MaintenanceRecord}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MaintenanceRecord} (`maintenance_records`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 정비번호 채번/조회, 설비별 정비일 역순 조회 및 Specification 동적 검색
 */
@Repository
public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long>, JpaSpecificationExecutor<MaintenanceRecord> {

    /**
     * 정비번호로 설비 예방정비·수리 이력을 단건 조회합니다.
     *
     * @param maintenanceNumber 정비 관리번호
     * @return 정비 이력 Optional
     */
    Optional<MaintenanceRecord> findByMaintenanceNumber(String maintenanceNumber);

    /**
     * 지정된 접두사로 시작하는 정비번호 중 내림차순 최상위(가장 큰 번호) 레코드를 조회합니다(신규 채번용).
     *
     * @param prefix 정비번호 접두사
     * @return 최상위 정비 이력 Optional
     */
    Optional<MaintenanceRecord> findTopByMaintenanceNumberStartingWithOrderByMaintenanceNumberDesc(String prefix);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 전체 정비 이력을 정비일 역순(최신순)으로 조회합니다.
     *
     * @return 정비일 내림차순 정렬된 정비 이력 목록
     */
    List<MaintenanceRecord> findAllByIsDeletedFalseOrderByMaintenanceDateDesc();

    /**
     * 특정 설비 ID에 대해 소프트 삭제되지 않은(`isDeleted = false`) 정비 이력을 정비일 역순으로 조회합니다.
     *
     * @param equipmentId 설비 ID
     * @return 정비일 내림차순 정렬된 해당 설비의 정비 이력 목록
     */
    List<MaintenanceRecord> findAllByEquipmentIdAndIsDeletedFalseOrderByMaintenanceDateDesc(Long equipmentId);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT maintenance_number FROM maintenance_records WHERE maintenance_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedMaintenanceNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
