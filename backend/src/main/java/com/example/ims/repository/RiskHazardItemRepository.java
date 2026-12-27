package com.example.ims.repository;

import com.example.ims.entity.RiskHazardItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 위험관리 FMEA 위해요인 항목({@link RiskHazardItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link RiskHazardItem} (`risk_hazard_items`)
 * [주요 조회 정책] 평가 ID별 항목 조회(항목번호 오름차순), 수용성/통제상태별 집계, 초기·잔여 위험 매트릭스(Severity × Probability) 집계
 */
@Repository
public interface RiskHazardItemRepository extends JpaRepository<RiskHazardItem, Long> {

    /**
     * 특정 위험관리 평가서 ID에 속한 위해요인 항목을 항목번호(`itemNo`) 오름차순으로 조회합니다.
     *
     * @param assessmentId 위험관리 평가서 ID
     * @return 항목번호 오름차순 정렬된 위해요인 항목 목록
     */
    List<RiskHazardItem> findByAssessmentIdOrderByItemNoAsc(Long assessmentId);

    /**
     * 위험관리 평가서 ID와 항목 ID로 위해요인 항목을 단건 조회하여 소속 평가서 검증과 함께 반환합니다.
     *
     * @param assessmentId 위험관리 평가서 ID
     * @param id 위해요인 항목 ID
     * @return 일치하는 위해요인 항목 Optional
     */
    Optional<RiskHazardItem> findByAssessmentIdAndId(Long assessmentId, Long id);

    /**
     * 특정 위험관리 평가서에 등록된 위해요인 항목 건수를 집계합니다.
     *
     * @param assessmentId 위험관리 평가서 ID
     * @return 위해요인 항목 건수
     */
    long countByAssessmentId(Long assessmentId);

    /**
     * 초기 위험 수용성(`initialAcceptability`) 기준별 위해요인 항목 건수를 집계합니다.
     *
     * @param acceptability 수용성 판정값
     * @return 해당 수용성 판정의 항목 건수
     */
    long countByInitialAcceptability(String acceptability);

    /**
     * 잔여 위험 수용성(`residualAcceptability`) 기준별 위해요인 항목 건수를 집계합니다.
     *
     * @param acceptability 수용성 판정값
     * @return 해당 수용성 판정의 항목 건수
     */
    long countByResidualAcceptability(String acceptability);

    /**
     * 위험 통제 상태(`controlStatus`)별 위해요인 항목 건수를 집계합니다.
     *
     * @param controlStatus 통제 상태값
     * @return 해당 통제 상태의 항목 건수
     */
    long countByControlStatus(String controlStatus);

    /**
     * 초기 위험 매트릭스(심각도 `initialSeverity` × 발생확률 `initialProbability`) 분포 건수를 그룹 집계합니다.
     *
     * @param assessmentId 특정 평가서 ID (null이면 전체 평가서 대상)
     * @return `[initialSeverity, initialProbability, COUNT]` 배열 목록
     */
    @Query("SELECT h.initialSeverity, h.initialProbability, COUNT(h) " +
           "FROM RiskHazardItem h " +
           "WHERE (:assessmentId IS NULL OR h.assessment.id = :assessmentId) " +
           "GROUP BY h.initialSeverity, h.initialProbability")
    List<Object[]> countInitialMatrix(@Param("assessmentId") Long assessmentId);

    /**
     * 잔여 위험 매트릭스(심각도 `residualSeverity` × 발생확률 `residualProbability`) 분포 건수를 그룹 집계합니다.
     *
     * @param assessmentId 특정 평가서 ID (null이면 전체 평가서 대상)
     * @return `[residualSeverity, residualProbability, COUNT]` 배열 목록
     */
    @Query("SELECT h.residualSeverity, h.residualProbability, COUNT(h) " +
           "FROM RiskHazardItem h " +
           "WHERE (:assessmentId IS NULL OR h.assessment.id = :assessmentId) " +
           "GROUP BY h.residualSeverity, h.residualProbability")
    List<Object[]> countResidualMatrix(@Param("assessmentId") Long assessmentId);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT item_no FROM risk_hazard_items WHERE assessment_id = :scopeId", nativeQuery = true)
    java.util.List<String> findUsedNumbers(@org.springframework.data.repository.query.Param("scopeId") Long scopeId);
}
