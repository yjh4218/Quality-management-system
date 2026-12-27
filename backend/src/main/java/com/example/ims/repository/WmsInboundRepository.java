package com.example.ims.repository;

import com.example.ims.entity.WmsInbound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;
import java.time.LocalDateTime;

/**
 * [기능 정의] WMS 입고 품질검사 마스터({@link WmsInbound}) 데이터 접근 및 검사 통계 리포지토리입니다.
 * [대상 엔티티/테이블] {@link WmsInbound} (`wms_inbound`)
 * [주요 조회 정책] 제조사 데이터 격리 조회, COA 미제출 기간 조회, 품목별 검사 난이도/부적합 통계 경량 배치 조회, `@SQLRestriction` 우회 Native Query 휴지통(`is_deleted = true`) 조회 및 복구
 */
public interface WmsInboundRepository extends JpaRepository<WmsInbound, Long>, JpaSpecificationExecutor<WmsInbound> {

    /**
     * 특정 제조사명(`manufacturer`)에 해당하는 입고 검사 목록을 조회합니다.
     *
     * @param manufacturer 제조사명
     * @return 해당 제조사의 입고 검사 목록
     */
    List<WmsInbound> findByManufacturer(String manufacturer);

    /**
     * 특정 제조사와 전체 판정 상태(`overallStatus`)에 해당하는 입고 검사 목록을 조회합니다.
     *
     * @param manufacturer 제조사명
     * @param status       전체 판정 상태
     * @return 조건에 일치하는 입고 검사 목록
     */
    List<WmsInbound> findByManufacturerAndOverallStatus(String manufacturer, WmsInbound.OverallStatus status);

    /**
     * 지정 일시(`date`) 이후에 입고된 모든 검사 목록을 조회합니다.
     *
     * @param date 기준 입고 일시
     * @return 기준 일시 이후의 입고 검사 목록
     */
    List<WmsInbound> findByInboundDateAfter(LocalDateTime date);

    /**
     * 지정 일시 이후에 입고된 검사 건 중 최신 50건을 입고일시(`inboundDate`) 내림차순으로 조회합니다.
     *
     * @param date 기준 입고 일시
     * @return 최신 50건의 입고 검사 목록
     */
    List<WmsInbound> findTop50ByInboundDateAfterOrderByInboundDateDesc(LocalDateTime date);

    /**
     * 특정 제조사의 지정 일시 이후 입고 검사 목록을 조회합니다.
     *
     * @param manufacturer 제조사명
     * @param date         기준 입고 일시
     * @return 해당 제조사의 기준 일시 이후 입고 검사 목록
     */
    List<WmsInbound> findByManufacturerAndInboundDateAfter(String manufacturer, LocalDateTime date);

    /**
     * 특정 제조사의 지정 일시 이후 입고 검사 중 최신 50건을 입고일시 내림차순으로 조회합니다.
     *
     * @param manufacturer 제조사명
     * @param date         기준 입고 일시
     * @return 해당 제조사의 최신 50건 입고 검사 목록
     */
    List<WmsInbound> findTop50ByManufacturerAndInboundDateAfterOrderByInboundDateDesc(String manufacturer, LocalDateTime date);

    /**
     * 특정 품질 판정일(`qualityDecisionDate`)에 해당하는 입고 검사 목록을 조회합니다.
     *
     * @param qualityDecisionDate 품질 판정일 문자열
     * @return 해당 판정일의 입고 검사 목록
     */
    List<WmsInbound> findByQualityDecisionDate(String qualityDecisionDate);

    /**
     * 입고일시(`inboundDate`)가 지정 기간(`start`~`end`)에 속하는 입고 검사 목록을 조회합니다.
     *
     * @param start 조회 시작 일시
     * @param end   조회 종료 일시
     * @return 기간 내 입고 검사 목록
     */
    List<WmsInbound> findByInboundDateBetween(LocalDateTime start, LocalDateTime end);

    /**
     * 입고일시 기간 및 품목코드(`itemCode`) 조건에 일치하는 입고 검사 목록을 조회합니다.
     *
     * @param start    조회 시작 일시
     * @param end      조회 종료 일시
     * @param itemCode 품목코드
     * @return 기간 및 품목코드에 일치하는 입고 검사 목록
     */
    List<WmsInbound> findByInboundDateBetweenAndItemCode(LocalDateTime start, LocalDateTime end, String itemCode);

    /**
     * GRN 번호(`grnNumber`)로 입고 검사 건을 단건 조회합니다.
     *
     * @param grnNumber GRN 번호
     * @return 입고 검사 엔티티(Optional)
     */
    java.util.Optional<WmsInbound> findByGrnNumber(String grnNumber);

    /**
     * 지정 기간 내 입고된 검사 건수를 집계합니다.
     *
     * @param start 조회 시작 일시
     * @param end   조회 종료 일시
     * @return 기간 내 입고 건수
     */
    long countByInboundDateBetween(LocalDateTime start, LocalDateTime end);

    /**
     * [휴지통] 소프트 삭제(`is_deleted = true`)된 입고 검사 항목을 Native Query로 `@SQLRestriction`을 우회하여 최종 수정일시 내림차순으로 조회합니다.
     *
     * @return 삭제된 입고 검사 목록
     */
    // [휴지통] 삭제된 항목 조회 (Native Query로 @SQLRestriction 우회)
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM wms_inbound WHERE is_deleted = true ORDER BY last_modified_at DESC", nativeQuery = true)
    List<WmsInbound> findDeletedInbounds();

    /**
     * [휴지통] 소프트 삭제된 입고 검사 항목의 `is_deleted` 플래그를 `false`로 되돌려 복구합니다(Native Query).
     *
     * @param id 복구할 입고 검사 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE wms_inbound SET is_deleted = false WHERE id = :id", nativeQuery = true)
    void restoreInbound(Long id);

    /**
     * 지정 입고 기간 내 국문 및 영문 COA 파일 경로(`coaFileUrl`, `coaFileUrlEng`)가 모두 미등록된 입고 검사 목록을 조회합니다.
     *
     * @param start 조회 시작 일시
     * @param end   조회 종료 일시
     * @return COA 미제출 입고 검사 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT w FROM WmsInbound w WHERE w.inboundDate BETWEEN :start AND :end " +
            "AND (w.coaFileUrl IS NULL OR w.coaFileUrl = '') " +
            "AND (w.coaFileUrlEng IS NULL OR w.coaFileUrlEng = '')")
    List<WmsInbound> findMissingCoaInDateRange(
            @org.springframework.data.repository.query.Param("start") LocalDateTime start, 
            @org.springframework.data.repository.query.Param("end") LocalDateTime end);

    /**
     * [입고검사 난이도 차등화] 품목코드 IN 배치 이력 경량 조회 (N+1 방지)
     * 반환 컬럼: `[itemCode, inboundDate, inboundInspectionStatus, inboundInspectionResult, finalInspectionResult, remark, finalInspectionRemarks, controlSampleRemarks, mfrRemarks, lotNumber]`
     *
     * @param itemCodes     조회할 품목코드 컬렉션
     * @param companyFilter 제조사 격리 필터 (선택, null이면 전체 조회)
     * @return 품목코드 오름차순·입고일시/ID 내림차순으로 정렬된 이력 프로젝션 배열 목록
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT w.itemCode, w.inboundDate, w.inboundInspectionStatus, w.inboundInspectionResult,
                   w.finalInspectionResult, w.remark, w.finalInspectionRemarks, w.controlSampleRemarks,
                   w.mfrRemarks, w.lotNumber
            FROM WmsInbound w
            WHERE w.itemCode IN :itemCodes
              AND (:companyFilter IS NULL OR w.manufacturer = :companyFilter)
            ORDER BY w.itemCode ASC, w.inboundDate DESC, w.id DESC
            """)
    List<Object[]> findInspectionHistoryByItemCodes(
            @org.springframework.data.repository.query.Param("itemCodes") java.util.Collection<String> itemCodes,
            @org.springframework.data.repository.query.Param("companyFilter") String companyFilter);

    /**
     * [입고검사 부적합 통계] DB 레벨 GROUP BY 품목별 총 입고 및 부적합 건수 집계
     * 반환 컬럼: `[itemCode, productName, manufacturer, totalCount, defectCount, maxDefectDate]`
     *
     * @param companyFilter 제조사 격리 필터 (선택, null이면 전체 조회)
     * @return 품목별 총 입고 건수 및 부적합 집계 배열 목록
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT w.itemCode,
                   MAX(w.productName),
                   MAX(w.manufacturer),
                   COUNT(w.id),
                   SUM(CASE WHEN (w.inboundInspectionResult = '부적합' OR w.finalInspectionResult = '부적합' OR w.inboundInspectionStatus = '반품') THEN 1 ELSE 0 END),
                   MAX(CASE WHEN (w.inboundInspectionResult = '부적합' OR w.finalInspectionResult = '부적합' OR w.inboundInspectionStatus = '반품') THEN w.inboundDate ELSE NULL END)
            FROM WmsInbound w
            WHERE (:companyFilter IS NULL OR w.manufacturer = :companyFilter)
            GROUP BY w.itemCode
            """)
    List<Object[]> findAggregatedItemInspectionStats(
            @org.springframework.data.repository.query.Param("companyFilter") String companyFilter);

    /**
     * [입고검사 부적합 통계] 검수 등급 및 최근 부적합 사유 산출용 경량 전체 이력 조회
     *
     * @param companyFilter 제조사 격리 필터 (선택, null이면 전체 조회)
     * @return 품목코드 오름차순·입고일시/ID 내림차순으로 정렬된 전체 검사 이력 배열 목록
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT w.itemCode, w.inboundDate, w.inboundInspectionStatus, w.inboundInspectionResult,
                   w.finalInspectionResult, w.remark, w.finalInspectionRemarks, w.controlSampleRemarks,
                   w.mfrRemarks, w.lotNumber
            FROM WmsInbound w
            WHERE (:companyFilter IS NULL OR w.manufacturer = :companyFilter)
            ORDER BY w.itemCode ASC, w.inboundDate DESC, w.id DESC
            """)
    List<Object[]> findAllInspectionHistoryForStats(
            @org.springframework.data.repository.query.Param("companyFilter") String companyFilter);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT grn_number FROM wms_inbound WHERE grn_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedGrnNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
