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
 * [주요 조회 패턴] 로그번호 조회, 키워드(`CAST(:keyword AS string)` 적용)·시스템 유형·상태별 페이징 검색 및 상태별 건수 집계
 */
@Repository
public interface ExternalIntegrationLogRepository extends JpaRepository<ExternalIntegrationLog, Long> {

    Optional<ExternalIntegrationLog> findByLogNumber(String logNumber);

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

    long countByStatus(IntegrationStatus status);
}
