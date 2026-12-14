package com.example.ims.repository;

import com.example.ims.entity.CoaRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 시험성적서(COA) 요청 발송·회신 이력({@link CoaRequestLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CoaRequestLog} (`coa_request_logs`)
 * [주요 조회 패턴] 입고 ID별 요청 이력 조회, 제조사명·상태·요청기간 기반 이력 검색
 */
@Repository
public interface CoaRequestLogRepository extends JpaRepository<CoaRequestLog, Long>, JpaSpecificationExecutor<CoaRequestLog> {

    List<CoaRequestLog> findByInboundId(Long inboundId);

    List<CoaRequestLog> findByInboundIdAndStatusNot(Long inboundId, String status);

    List<CoaRequestLog> findByStatus(String status);

    List<CoaRequestLog> findAllByOrderByRequestedAtDesc();

    /**
     * 제조사명, 상태, 요청일시 범위 조건으로 COA 요청 이력을 최신순 조회합니다.
     *
     * @param manufacturer 제조사명 부분일치 키워드 (null 허용)
     * @param status       요청 상태 (null 허용)
     * @param startDate    조회 시작 일시 (null 허용)
     * @param endDate      조회 종료 일시 (null 허용)
     * @return 조건에 일치하는 {@link CoaRequestLog} 목록
     */
    @Query("SELECT c FROM CoaRequestLog c WHERE " +
           "(:manufacturer IS NULL OR c.manufacturer LIKE %:manufacturer%) AND " +
           "(:status IS NULL OR c.status = :status) AND " +
           "(:startDate IS NULL OR c.requestedAt >= :startDate) AND " +
           "(:endDate IS NULL OR c.requestedAt <= :endDate) " +
           "ORDER BY c.requestedAt DESC")
    List<CoaRequestLog> searchHistory(
            @Param("manufacturer") String manufacturer,
            @Param("status") String status,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );
}
