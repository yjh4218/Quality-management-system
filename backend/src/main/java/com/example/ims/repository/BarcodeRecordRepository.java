package com.example.ims.repository;

import com.example.ims.entity.BarcodeRecord;
import com.example.ims.entity.BarcodeStatus;
import com.example.ims.entity.BarcodeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 제품 바코드·UDI·GTIN·로트 이력({@link BarcodeRecord}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link BarcodeRecord} (`barcode_records`)
 * [주요 조회 정책] 바코드 값/배치번호 조회, 다중 키워드·유형·상태 페이징 검색(`CAST(:keyword AS string)` 적용)
 */
@Repository
public interface BarcodeRecordRepository extends JpaRepository<BarcodeRecord, Long> {

    /**
     * 바코드 값(`barcodeValue`)으로 바코드 이력 단건을 조회합니다.
     *
     * @param barcodeValue 바코드 문자열 값
     * @return 조회된 {@link BarcodeRecord} Optional
     */
    Optional<BarcodeRecord> findByBarcodeValue(String barcodeValue);

    /**
     * 배치(로트) 번호로 연계된 바코드 이력 목록을 조회합니다.
     *
     * @param batchNumber 배치(로트) 번호
     * @return 해당 배치의 바코드 이력 목록
     */
    List<BarcodeRecord> findByBatchNumber(String batchNumber);

    /**
     * 키워드(바코드·배치·GTIN·시리얼)와 바코드 유형·상태 조건으로 바코드 이력을 ID 내림차순 페이징 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 방지를 위해 `:keyword`를 `CAST(:keyword AS string)`으로 바인딩합니다.
     *
     * @param keyword     검색 키워드 (null/빈 문자열 허용)
     * @param barcodeType 바코드 유형 필터 (null 허용)
     * @param status      바코드 상태 필터 (null 허용)
     * @param pageable    페이징 정보
     * @return 검색 결과 페이지 (`id` 내림차순)
     */
    @Query("SELECT r FROM BarcodeRecord r WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           " LOWER(r.barcodeValue) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(r.batchNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(r.gtin) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(r.serialNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:barcodeType IS NULL OR r.barcodeType = :barcodeType) AND " +
           "(:status IS NULL OR r.status = :status) " +
           "ORDER BY r.id DESC")
    Page<BarcodeRecord> searchBarcodes(
            @Param("keyword") String keyword,
            @Param("barcodeType") BarcodeType barcodeType,
            @Param("status") BarcodeStatus status,
            Pageable pageable
    );
}
