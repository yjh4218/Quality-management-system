package com.example.ims.repository;

import com.example.ims.entity.VigilanceReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 이상사례 및 규제기관 보고(Vigilance Report, {@link VigilanceReport}) 데이터 접근 및 KPI 리포지토리입니다.
 * [대상 엔티티/테이블] {@link VigilanceReport} (`vigilance_reports`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 기본 필터링, 생성일시(`createdAt`) 내림차순 조회, Specification 동적 검색 및 단일 쿼리 보고기한 임박/초과 KPI 프로젝션 집계
 */
@Repository
public interface VigilanceReportRepository extends JpaRepository<VigilanceReport, Long>, JpaSpecificationExecutor<VigilanceReport> {

    /**
     * 보고서 번호(`reportNumber`)로 이상사례 보고를 단건 조회합니다.
     *
     * @param reportNumber 이상사례 보고서 번호
     * @return 이상사례 보고 엔티티(Optional)
     */
    Optional<VigilanceReport> findByReportNumber(String reportNumber);

    /**
     * 특정 접두사로 시작하는 보고서 번호 중 내림차순 최상위 1건을 조회합니다(신규 번호 채번용).
     *
     * @param prefix 보고서 번호 접두사
     * @return 최상위 이상사례 보고 엔티티(Optional)
     */
    Optional<VigilanceReport> findTopByReportNumberStartingWithOrderByReportNumberDesc(String prefix);

    /**
     * 삭제되지 않은(`isDeleted = false`) 전체 이상사례 보고 목록을 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @return 최신순으로 정렬된 이상사례 보고 목록
     */
    List<VigilanceReport> findAllByIsDeletedFalseOrderByCreatedAtDesc();

    /**
     * 삭제되지 않은 이상사례 보고를 대상으로 전체·작성중·기한초과·기한임박·제출완료·CAPA연계 KPI 건수를 단일 쿼리로 집계합니다.
     *
     * @param today          기준일(오늘)
     * @param threeDaysLater 보고기한 임박 기준일(오늘+3일)
     * @return 이상사례 보고 KPI 요약 프로젝션
     */
    @Query("""
        SELECT
            COUNT(v) AS totalReports,
            SUM(CASE WHEN v.submissionStatus = com.example.ims.entity.VigilanceSubmissionStatus.DRAFT THEN 1L ELSE 0L END) AS draftReports,
            SUM(CASE WHEN v.submissionStatus = com.example.ims.entity.VigilanceSubmissionStatus.DRAFT AND v.dueDate < :today THEN 1L ELSE 0L END) AS overdueReports,
            SUM(CASE WHEN v.submissionStatus = com.example.ims.entity.VigilanceSubmissionStatus.DRAFT AND v.dueDate >= :today AND v.dueDate <= :threeDaysLater THEN 1L ELSE 0L END) AS dueSoonReports,
            SUM(CASE WHEN v.submissionStatus IN (com.example.ims.entity.VigilanceSubmissionStatus.SUBMITTED, com.example.ims.entity.VigilanceSubmissionStatus.ACKNOWLEDGED, com.example.ims.entity.VigilanceSubmissionStatus.CLOSED) THEN 1L ELSE 0L END) AS submittedReports,
            SUM(CASE WHEN v.capaRequired = true THEN 1L ELSE 0L END) AS capaLinkedReports
        FROM VigilanceReport v
        WHERE v.isDeleted = false
    """)
    VigilanceKpiProjection getKpiSummary(@Param("today") LocalDate today, @Param("threeDaysLater") LocalDate threeDaysLater);

    /**
     * 이상사례 보고 KPI 요약 집계용 Spring Data JPA 프로젝션 인터페이스입니다.
     */
    interface VigilanceKpiProjection {
        Long getTotalReports();
        Long getDraftReports();
        Long getOverdueReports();
        Long getDueSoonReports();
        Long getSubmittedReports();
        Long getCapaLinkedReports();
    }

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT report_number FROM vigilance_reports WHERE report_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedReportNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
