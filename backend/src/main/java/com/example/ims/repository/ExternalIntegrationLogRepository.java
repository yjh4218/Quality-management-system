package com.example.ims.repository;

import com.example.ims.entity.ExternalIntegrationLog;
import com.example.ims.entity.IntegrationStatus;
import com.example.ims.entity.IntegrationSystemType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] ERP/WMS 등 외부 시스템 연동 로그({@link ExternalIntegrationLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ExternalIntegrationLog} (`external_integration_logs`)
 * [주요 조회 정책] 로그번호 조회, 키워드(`CAST(:keyword AS string)` 적용)·시스템 유형·상태별 페이징 검색 및 상태별 건수 집계
 */
@Repository
public interface ExternalIntegrationLogRepository extends JpaRepository<ExternalIntegrationLog, Long> {

    /**
     * 연동 로그 번호로 외부 시스템 연동 로그를 단건 조회합니다.
     *
     * @param logNumber 연동 로그 번호
     * @return 외부 시스템 연동 로그 (Optional)
     */
    Optional<ExternalIntegrationLog> findByLogNumber(String logNumber);

    /**
     * 키워드(로그번호, 대상 배치번호, 대사 메모), 연동 시스템 유형, 연동 상태로 로그를 페이징 검색합니다.
     *
     * @param keyword 검색 키워드
     * @param systemType 외부 시스템 유형 필터
     * @param status 연동 상태 필터
     * @param pageable 페이징 정보
     * @return 검색 조건에 일치하는 외부 시스템 연동 로그 페이지
     */
    @Query("SELECT l FROM ExternalIntegrationLog l WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           " LOWER(l.logNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(l.targetBatchNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           " LOWER(l.reconciliationNotes) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:systemType IS NULL OR l.systemType = :systemType) AND " +
           "(:status IS NULL OR l.status = :status) " +
           "ORDER BY l.id DESC")
    Page<ExternalIntegrationLog> searchLogs(
            @Param("keyword") String keyword,
            @Param("systemType") IntegrationSystemType systemType,
            @Param("status") IntegrationStatus status,
            Pageable pageable
    );

    /**
     * 지정된 연동 상태에 해당하는 로그 건수를 집계합니다.
     *
     * @param status 연동 상태
     * @return 해당 상태의 로그 건수
     */
    long countByStatus(IntegrationStatus status);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT log_number FROM external_integration_logs WHERE log_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedLogNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
