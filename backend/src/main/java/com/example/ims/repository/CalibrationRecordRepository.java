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
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외 최신 교정일순 조회, 설비별 이력, 교정 판정(`CalibrationResult`)별 집계 및 Specification 동적 검색
 */
@Repository
public interface CalibrationRecordRepository extends JpaRepository<CalibrationRecord, Long>, JpaSpecificationExecutor<CalibrationRecord> {

    /**
     * 교정 번호(`calibrationNumber`)로 교정 이력 단건을 조회합니다.
     *
     * @param calibrationNumber 교정 번호
     * @return 조회된 {@link CalibrationRecord} Optional
     */
    Optional<CalibrationRecord> findByCalibrationNumber(String calibrationNumber);

    /**
     * 지정된 접두어로 시작하는 교정 번호 중 가장 큰 번호(최신 채번)를 내림차순으로 조회합니다.
     *
     * @param prefix 교정 번호 접두어
     * @return 가장 큰 교정 번호를 가진 {@link CalibrationRecord} Optional
     */
    Optional<CalibrationRecord> findTopByCalibrationNumberStartingWithOrderByCalibrationNumberDesc(String prefix);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 전체 교정 이력을 교정일(`calibrationDate`) 내림차순으로 조회합니다.
     *
     * @return 미삭제 교정 이력 목록 (최신 교정일순)
     */
    List<CalibrationRecord> findAllByIsDeletedFalseOrderByCalibrationDateDesc();

    /**
     * 특정 설비 ID에 대해 소프트 삭제되지 않은(`isDeleted = false`) 교정 이력을 교정일(`calibrationDate`) 내림차순으로 조회합니다.
     *
     * @param equipmentId 설비/계측기 ID
     * @return 해당 설비의 미삭제 교정 이력 목록 (최신 교정일순)
     */
    List<CalibrationRecord> findAllByEquipmentIdAndIsDeletedFalseOrderByCalibrationDateDesc(Long equipmentId);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 교정 이력 중 지정된 판정 결과(`CalibrationResult`) 건수를 집계합니다.
     *
     * @param result 교정 판정 결과
     * @return 해당 판정 결과의 미삭제 이력 건수
     */
    long countByResultAndIsDeletedFalse(CalibrationResult result);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT calibration_number FROM calibration_records WHERE calibration_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedCalibrationNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
