package com.example.ims.repository;

import com.example.ims.entity.WmsInbound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;
import java.time.LocalDateTime;

/**
 * [기능 정의] WMS 입고 품질검사 마스터({@link WmsInbound}) 데이터 접근 및 검사 통계 리포지토리입니다.
 * [대상 엔티티/테이블] {@link WmsInbound} (`wms_inbound`)
 * [주요 조회 패턴] 제조사 격리 조회, COA 미제출 기간 조회, 품목별 검사 난이도/부적합 통계 경량 배치 조회, `@SQLRestriction` 우회 휴지통 조회/복구
 */
public interface WmsInboundRepository extends JpaRepository<WmsInbound, Long>, JpaSpecificationExecutor<WmsInbound> {
    List<WmsInbound> findByManufacturer(String manufacturer);

    List<WmsInbound> findByManufacturerAndOverallStatus(String manufacturer, WmsInbound.OverallStatus status);

    List<WmsInbound> findByInboundDateAfter(LocalDateTime date);
    List<WmsInbound> findTop50ByInboundDateAfterOrderByInboundDateDesc(LocalDateTime date);

    List<WmsInbound> findByManufacturerAndInboundDateAfter(String manufacturer, LocalDateTime date);
    List<WmsInbound> findTop50ByManufacturerAndInboundDateAfterOrderByInboundDateDesc(String manufacturer, LocalDateTime date);

    List<WmsInbound> findByQualityDecisionDate(String qualityDecisionDate);
    List<WmsInbound> findByInboundDateBetween(LocalDateTime start, LocalDateTime end);
    List<WmsInbound> findByInboundDateBetweenAndItemCode(LocalDateTime start, LocalDateTime end, String itemCode);
    java.util.Optional<WmsInbound> findByGrnNumber(String grnNumber);
    long countByInboundDateBetween(LocalDateTime start, LocalDateTime end);

    // [휴지통] 삭제된 항목 조회 (Native Query로 @SQLRestriction 우회)
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM wms_inbound WHERE is_deleted = true ORDER BY last_modified_at DESC", nativeQuery = true)
    List<WmsInbound> findDeletedInbounds();

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE wms_inbound SET is_deleted = false WHERE id = :id", nativeQuery = true)
    void restoreInbound(Long id);

    @org.springframework.data.jpa.repository.Query("SELECT w FROM WmsInbound w WHERE w.inboundDate BETWEEN :start AND :end " +
            "AND (w.coaFileUrl IS NULL OR w.coaFileUrl = '') " +
            "AND (w.coaFileUrlEng IS NULL OR w.coaFileUrlEng = '')")
    List<WmsInbound> findMissingCoaInDateRange(
            @org.springframework.data.repository.query.Param("start") LocalDateTime start, 
            @org.springframework.data.repository.query.Param("end") LocalDateTime end);

    /**
     * [입고검사 난이도 차등화] 품목코드 IN 배치 이력 경량 조회 (N+1 방지)
     * 반환 컬럼: [itemCode, inboundDate, inboundInspectionStatus, inboundInspectionResult, finalInspectionResult, remark, finalInspectionRemarks, controlSampleRemarks, mfrRemarks, lotNumber]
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
     * 반환 컬럼: [itemCode, productName, manufacturer, totalCount, defectCount, maxDefectDate]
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
}
