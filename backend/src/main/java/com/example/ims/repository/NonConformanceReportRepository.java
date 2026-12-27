package com.example.ims.repository;

import com.example.ims.entity.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 부적합 보고서(NCR, {@link NonConformanceReport}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link NonConformanceReport} (`non_conformance_reports`)
 * [주요 조회 정책] 로트/원본 이력 연계 조회, 다중 조건 및 기간 페이징 검색(`CAST(:keyword AS string)`으로 PostgreSQL `lower(bytea)` 회피), 상태·격리·처분 통계 집계
 */
@Repository
public interface NonConformanceReportRepository extends JpaRepository<NonConformanceReport, Long>, JpaSpecificationExecutor<NonConformanceReport> {

    /**
     * NCR 번호로 부적합 보고서를 단건 조회합니다.
     *
     * @param ncrNumber NCR 관리번호
     * @return 부적합 보고서 Optional
     */
    Optional<NonConformanceReport> findByNcrNumber(String ncrNumber);

    /**
     * 지정된 접두사로 시작하는 NCR 번호 중 내림차순 최상위 레코드를 조회합니다(신규 채번용).
     *
     * @param prefix NCR 번호 접두사
     * @return 최상위 부적합 보고서 Optional
     */
    Optional<NonConformanceReport> findTopByNcrNumberStartingWithOrderByNcrNumberDesc(String prefix);

    /**
     * 로트 번호로 연관된 부적합 보고서 목록을 조회합니다.
     *
     * @param lotNumber 로트 번호
     * @return 해당 로트의 부적합 보고서 목록
     */
    List<NonConformanceReport> findByLotNumber(String lotNumber);

    /**
     * 로트 번호와 상태 집합에 해당하는 부적합 보고서 목록을 조회합니다(진행 중 NCR 중복 확인 등).
     *
     * @param lotNumber 로트 번호
     * @param statuses 조회할 NCR 상태 컬렉션
     * @return 조건에 일치하는 부적합 보고서 목록
     */
    List<NonConformanceReport> findByLotNumberAndStatusIn(String lotNumber, Collection<NcrStatus> statuses);

    /**
     * 원본 도메인 유형, 원본 레코드 ID 및 상태 집합으로 연계된 부적합 보고서를 조회합니다.
     *
     * @param sourceType 원본 도메인 유형
     * @param sourceRecordId 원본 레코드 ID
     * @param statuses 조회할 NCR 상태 컬렉션
     * @return 연계된 부적합 보고서 목록
     */
    List<NonConformanceReport> findBySourceTypeAndSourceRecordIdAndStatusIn(String sourceType, Long sourceRecordId, Collection<NcrStatus> statuses);

    /**
     * 원본 레코드 ID와 상태 집합으로 부적합 보고서 목록을 조회합니다.
     *
     * @param sourceRecordId 원본 레코드 ID
     * @param statuses 조회할 NCR 상태 컬렉션
     * @return 연계된 부적합 보고서 목록
     */
    List<NonConformanceReport> findBySourceRecordIdAndStatusIn(Long sourceRecordId, Collection<NcrStatus> statuses);

    // PostgreSQL 17 lower(bytea) 오류 회피를 위해 :keyword에 CAST(... AS string) 적용
    /**
     * 키워드 및 발생단계·심각도·상태·격리상태 조건으로 부적합 보고서를 ID 역순 페이징 검색합니다.
     * <p>PostgreSQL 17 `lower(bytea)` 오류 방지를 위해 `CAST(:keyword AS string)`을 사용합니다.</p>
     *
     * @param keyword NCR번호/제목/품목명/품목코드/로트번호/공급사명 통합 검색어(null/빈 문자열 허용)
     * @param stage 발생 단계 필터(null 허용)
     * @param severity 심각도 필터(null 허용)
     * @param status NCR 상태 필터(null 허용)
     * @param quarantineStatus 격리 상태 필터(null 허용)
     * @param pageable 페이징 정보
     * @return ID 내림차순 정렬된 부적합 보고서 페이지
     */
    @Query("SELECT n FROM NonConformanceReport n WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           " LOWER(n.ncrNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.productName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.itemCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.lotNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.supplierName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:stage IS NULL OR n.stage = :stage) AND " +
           "(:severity IS NULL OR n.severity = :severity) AND " +
           "(:status IS NULL OR n.status = :status) AND " +
           "(:quarantineStatus IS NULL OR n.quarantineStatus = :quarantineStatus) " +
           "ORDER BY n.id DESC")
    Page<NonConformanceReport> searchNcrs(
            @Param("keyword") String keyword,
            @Param("stage") NcrOccurrenceStage stage,
            @Param("severity") NcrSeverity severity,
            @Param("status") NcrStatus status,
            @Param("quarantineStatus") QuarantineStatus quarantineStatus,
            Pageable pageable
    );

    // 발생일(occurredDate) 우선, 미입력 시 등록일시(createdAt) 기준 기간 필터 적용
    /**
     * 키워드, 상태 필터 및 발생일/등록일시 기간 조건으로 부적합 보고서를 ID 역순 페이징 검색합니다.
     * <p>`occurredDate`가 존재하면 `startDate ~ endDate`를, 없으면 `createdAt`의 `startDt ~ endDt`를 기준으로 기간을 필터링합니다.</p>
     *
     * @param keyword 통합 검색 키워드(null/빈 문자열 허용)
     * @param stage 발생 단계 필터(null 허용)
     * @param severity 심각도 필터(null 허용)
     * @param status NCR 상태 필터(null 허용)
     * @param quarantineStatus 격리 상태 필터(null 허용)
     * @param startDate 발생일 기준 시작일
     * @param endDate 발생일 기준 종료일
     * @param startDt 등록일시 기준 시작일시
     * @param endDt 등록일시 기준 종료일시
     * @param pageable 페이징 정보
     * @return ID 내림차순 정렬된 부적합 보고서 페이지
     */
    @Query("SELECT n FROM NonConformanceReport n WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           " LOWER(n.ncrNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.productName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.itemCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.lotNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(n.supplierName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:stage IS NULL OR n.stage = :stage) AND " +
           "(:severity IS NULL OR n.severity = :severity) AND " +
           "(:status IS NULL OR n.status = :status) AND " +
           "(:quarantineStatus IS NULL OR n.quarantineStatus = :quarantineStatus) AND " +
           "((n.occurredDate IS NOT NULL AND n.occurredDate BETWEEN :startDate AND :endDate) OR " +
           " (n.occurredDate IS NULL AND n.createdAt BETWEEN :startDt AND :endDt)) " +
           "ORDER BY n.id DESC")
    Page<NonConformanceReport> searchNcrsInRange(
            @Param("keyword") String keyword,
            @Param("stage") NcrOccurrenceStage stage,
            @Param("severity") NcrSeverity severity,
            @Param("status") NcrStatus status,
            @Param("quarantineStatus") QuarantineStatus quarantineStatus,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("startDt") LocalDateTime startDt,
            @Param("endDt") LocalDateTime endDt,
            Pageable pageable
    );

    /**
     * 지정된 상태 집합에 해당하는 NCR 건수를 집계합니다.
     *
     * @param statuses 집계할 NCR 상태 컬렉션
     * @return 조건에 일치하는 NCR 건수
     */
    long countByStatusIn(Collection<NcrStatus> statuses);

    /**
     * 특정 격리 상태에 있는 NCR 건수를 집계합니다.
     *
     * @param quarantineStatus 격리 상태
     * @return 해당 격리 상태의 NCR 건수
     */
    long countByQuarantineStatus(QuarantineStatus quarantineStatus);

    /**
     * 지정된 처분 유형 집합에 해당하는 NCR 건수를 집계합니다.
     *
     * @param types 집계할 처분 유형 컬렉션
     * @return 해당 처분 유형의 NCR 건수
     */
    long countByDispositionTypeIn(Collection<NcrDispositionType> types);

    /**
     * CAPA 연계가 필수이거나 특정 CAPA 연계 상태에 해당하는 NCR 건수를 집계합니다.
     *
     * @param status CAPA 연계 상태
     * @return 조건에 일치하는 NCR 건수
     */
    long countByCapaRequiredTrueOrCapaStatus(CapaLinkageStatus status);

    /**
     * 지정된 상태이면서 특정 시점 이후에 종결(`closedAt`)된 NCR 건수를 집계합니다.
     *
     * @param status NCR 상태
     * @param since 종결 일시 기준 하한
     * @return 조건에 일치하는 NCR 건수
     */
    long countByStatusAndClosedAtAfter(NcrStatus status, LocalDateTime since);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT ncr_number FROM ncr_reports WHERE ncr_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedNcrNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
