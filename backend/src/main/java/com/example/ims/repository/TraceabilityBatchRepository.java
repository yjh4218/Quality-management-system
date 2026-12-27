package com.example.ims.repository;

import com.example.ims.entity.BatchStage;
import com.example.ims.entity.TraceabilityBatch;
import com.example.ims.entity.TraceabilityQualityStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 원료·반제품·완제품 LOT 추적 배치({@link TraceabilityBatch}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link TraceabilityBatch} (`traceability_batches`)
 * [주요 조회 정책] 배치번호 단건/IN 조회, 키워드(`CAST(:keyword AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피)·배치단계·품질상태·제조일(또는 생성일) 기간별 ID 내림차순 페이징 검색 및 단계/품질상태별 집계
 */
@Repository
public interface TraceabilityBatchRepository extends JpaRepository<TraceabilityBatch, Long>, JpaSpecificationExecutor<TraceabilityBatch> {

    /**
     * 배치번호(`batchNumber`)로 LOT 추적 배치 정보를 단건 조회합니다.
     *
     * @param batchNumber 배치번호
     * @return LOT 추적 배치 엔티티(Optional)
     */
    Optional<TraceabilityBatch> findByBatchNumber(String batchNumber);

    /**
     * 특정 배치 단계(`batchStage`)에 해당하는 모든 배치 목록을 조회합니다.
     *
     * @param batchStage 배치 단계(원료/반제품/완제품 등)
     * @return 해당 단계의 배치 목록
     */
    List<TraceabilityBatch> findByBatchStage(BatchStage batchStage);

    /**
     * 여러 배치번호 목록에 해당하는 배치 엔티티들을 일괄(IN) 조회합니다.
     *
     * @param batchNumbers 배치번호 목록
     * @return 조회된 배치 엔티티 목록
     */
    List<TraceabilityBatch> findByBatchNumberIn(List<String> batchNumbers);

    /**
     * 키워드, 배치 단계, 품질 상태 조건으로 LOT 추적 배치를 페이징 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:keyword AS string)`을 적용하며 ID 내림차순으로 정렬합니다.
     *
     * @param keyword       배치번호/품목명/품목코드/공급사·제조사명 검색 키워드 (선택)
     * @param batchStage    배치 단계 (선택)
     * @param qualityStatus 품질 상태 (선택)
     * @param pageable      페이징 정보
     * @return ID 내림차순으로 정렬된 배치 페이지
     */
    @Query("SELECT b FROM TraceabilityBatch b WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           " LOWER(b.batchNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(b.itemName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(b.itemCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(b.supplierOrManufacturer) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:batchStage IS NULL OR b.batchStage = :batchStage) AND " +
           "(:qualityStatus IS NULL OR b.qualityStatus = :qualityStatus) " +
           "ORDER BY b.id DESC")
    Page<TraceabilityBatch> searchBatches(
            @Param("keyword") String keyword,
            @Param("batchStage") BatchStage batchStage,
            @Param("qualityStatus") TraceabilityQualityStatus qualityStatus,
            Pageable pageable
    );

    /**
     * 키워드, 배치 단계, 품질 상태 및 제조일(제조일이 null인 경우 생성일시) 기간 조건으로 LOT 추적 배치를 페이징 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:keyword AS string)`을 적용하며 ID 내림차순으로 정렬합니다.
     *
     * @param keyword       배치번호/품목명/품목코드/공급사·제조사명 검색 키워드 (선택)
     * @param batchStage    배치 단계 (선택)
     * @param qualityStatus 품질 상태 (선택)
     * @param startDate     제조일 검색 시작일
     * @param endDate       제조일 검색 종료일
     * @param startDt       생성일시 대체 검색 시작 시각(`manufacturingDate`가 null인 경우 사용)
     * @param endDt         생성일시 대체 검색 종료 시각(`manufacturingDate`가 null인 경우 사용)
     * @param pageable      페이징 정보
     * @return ID 내림차순으로 정렬된 배치 페이지
     */
    @Query("SELECT b FROM TraceabilityBatch b WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           " LOWER(b.batchNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(b.itemName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(b.itemCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(b.supplierOrManufacturer) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:batchStage IS NULL OR b.batchStage = :batchStage) AND " +
           "(:qualityStatus IS NULL OR b.qualityStatus = :qualityStatus) AND " +
           "((b.manufacturingDate IS NOT NULL AND b.manufacturingDate BETWEEN :startDate AND :endDate) OR " +
           " (b.manufacturingDate IS NULL AND b.createdAt BETWEEN :startDt AND :endDt)) " +
           "ORDER BY b.id DESC")
    Page<TraceabilityBatch> searchBatchesInRange(
            @Param("keyword") String keyword,
            @Param("batchStage") BatchStage batchStage,
            @Param("qualityStatus") TraceabilityQualityStatus qualityStatus,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("startDt") LocalDateTime startDt,
            @Param("endDt") LocalDateTime endDt,
            Pageable pageable
    );

    /**
     * 특정 배치 단계에 해당하는 배치 건수를 집계합니다.
     *
     * @param batchStage 배치 단계
     * @return 해당 단계의 배치 건수
     */
    long countByBatchStage(BatchStage batchStage);

    /**
     * 특정 품질 상태에 해당하는 배치 건수를 집계합니다.
     *
     * @param status 품질 상태
     * @return 해당 품질 상태의 배치 건수
     */
    long countByQualityStatus(TraceabilityQualityStatus status);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT batch_number FROM traceability_batches WHERE batch_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedBatchNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
