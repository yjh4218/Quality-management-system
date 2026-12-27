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
 * [주요 조회 정책] CAPA 번호 채번/조회, Specification 동적 검색, 네이티브 SQL 단일 쿼리 KPI 요약 프로젝션(`CapaKpiProjection`)
 */
@Repository
public interface CapaRecordRepository extends JpaRepository<CapaRecord, Long>, JpaSpecificationExecutor<CapaRecord> {

    /**
     * CAPA 번호로 단건 CAPA 마스터를 조회합니다.
     *
     * @param capaNumber CAPA 번호
     * @return 조회된 CAPA 마스터(없으면 빈 Optional)
     */
    Optional<CapaRecord> findByCapaNumber(String capaNumber);

    /**
     * 지정된 접두어로 시작하는 CAPA 번호 중 내림차순 기준 가장 큰 최신 1건을 조회합니다(채번용).
     *
     * @param prefix CAPA 번호 접두어
     * @return 가장 최근 CAPA 마스터(없으면 빈 Optional)
     */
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

    /**
     * 네이티브 SQL 기반 CAPA KPI 요약 집계 결과를 매핑하는 프로젝션 인터페이스입니다.
     */
    interface CapaKpiProjection {
        long getTotalCapas();
        long getInProgressCapas();
        long getPendingEffectivenessCapas();
        long getOverdueCapas();
        long getCriticalOrHighRiskCapas();
        long getClosedEffectiveCapas();
    }

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT capa_number FROM capa_records WHERE capa_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedCapaNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
