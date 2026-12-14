package com.example.ims.repository;

import com.example.ims.entity.CalibrationRecord;
import com.example.ims.entity.CalibrationResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 설비·계측기 교정 이력({@link CalibrationRecord}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CalibrationRecord} (`calibration_records`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외 최신 교정일순 조회, 설비별 이력, 교정 판정(`CalibrationResult`)별 집계 및 Specification 동적 검색
 */
@Repository
public interface CalibrationRecordRepository extends JpaRepository<CalibrationRecord, Long>, JpaSpecificationExecutor<CalibrationRecord> {

    Optional<CalibrationRecord> findByCalibrationNumber(String calibrationNumber);

    Optional<CalibrationRecord> findTopByCalibrationNumberStartingWithOrderByCalibrationNumberDesc(String prefix);

    List<CalibrationRecord> findAllByIsDeletedFalseOrderByCalibrationDateDesc();

    List<CalibrationRecord> findAllByEquipmentIdAndIsDeletedFalseOrderByCalibrationDateDesc(Long equipmentId);

    long countByResultAndIsDeletedFalse(CalibrationResult result);
}
