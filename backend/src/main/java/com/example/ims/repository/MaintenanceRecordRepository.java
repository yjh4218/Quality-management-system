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
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 정비번호 채번/조회, 설비별 정비일 역순 조회 및 Specification 동적 검색
 */
@Repository
public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long>, JpaSpecificationExecutor<MaintenanceRecord> {

    Optional<MaintenanceRecord> findByMaintenanceNumber(String maintenanceNumber);

    Optional<MaintenanceRecord> findTopByMaintenanceNumberStartingWithOrderByMaintenanceNumberDesc(String prefix);

    List<MaintenanceRecord> findAllByIsDeletedFalseOrderByMaintenanceDateDesc();

    List<MaintenanceRecord> findAllByEquipmentIdAndIsDeletedFalseOrderByMaintenanceDateDesc(Long equipmentId);
}
