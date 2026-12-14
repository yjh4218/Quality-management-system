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
 * [주요 조회 패턴] 배치번호 조회, 키워드(`CAST(:keyword AS string)` 적용)·단계·품질상태·제조일 기간별 페이징 검색 및 집계
 */
@Repository
public interface TraceabilityBatchRepository extends JpaRepository<TraceabilityBatch, Long>, JpaSpecificationExecutor<TraceabilityBatch> {

    Optional<TraceabilityBatch> findByBatchNumber(String batchNumber);

    List<TraceabilityBatch> findByBatchStage(BatchStage batchStage);

    List<TraceabilityBatch> findByBatchNumberIn(List<String> batchNumbers);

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

    long countByBatchStage(BatchStage batchStage);

    long countByQualityStatus(TraceabilityQualityStatus status);
}
