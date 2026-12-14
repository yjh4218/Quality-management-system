package com.example.ims.repository;

import com.example.ims.entity.CapaRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] 시정·예방조치(CAPA) 마스터({@link CapaRecord}) 데이터 접근 및 KPI 통계 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CapaRecord} (`capa_records`)
 * [주요 조회 패턴] CAPA 번호 채번/조회, Specification 동적 검색, 네이티브 SQL 단일 쿼리 KPI 요약 프로젝션(`CapaKpiProjection`)
 */
@Repository
public interface CapaRecordRepository extends JpaRepository<CapaRecord, Long>, JpaSpecificationExecutor<CapaRecord> {

    Optional<CapaRecord> findByCapaNumber(String capaNumber);

    Optional<CapaRecord> findTopByCapaNumberStartingWithOrderByCapaNumberDesc(String prefix);

    /**
     * 전체 CAPA 현황 KPI(총 건수, 진행중, 효과성 검토 대기, 기한 초과, 고위험, 효과적 종결)를 단일 쿼리로 집계합니다.
     *
     * @return KPI 요약 프로젝션 {@link CapaKpiProjection}
     */
    @Query(value = """
        SELECT
            COUNT(*) AS totalCapas,
            COUNT(CASE WHEN status IN ('ACTION_PLANNING', 'IMPLEMENTATION') THEN 1 END) AS inProgressCapas,
            COUNT(CASE WHEN status = 'EFFECTIVENESS_REVIEW' THEN 1 END) AS pendingEffectivenessCapas,
            COUNT(CASE WHEN status NOT IN ('CLOSED', 'VOID') AND target_completion_date < CURRENT_DATE THEN 1 END) AS overdueCapas,
            COUNT(CASE WHEN risk_level IN ('CRITICAL', 'HIGH') THEN 1 END) AS criticalOrHighRiskCapas,
            COUNT(CASE WHEN status = 'CLOSED' AND effectiveness_result = 'EFFECTIVE' THEN 1 END) AS closedEffectiveCapas
        FROM capa_records
    """, nativeQuery = true)
    CapaKpiProjection getKpiSummary();

    interface CapaKpiProjection {
        long getTotalCapas();
        long getInProgressCapas();
        long getPendingEffectivenessCapas();
        long getOverdueCapas();
        long getCriticalOrHighRiskCapas();
        long getClosedEffectiveCapas();
    }
}
