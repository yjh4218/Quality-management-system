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
 * [주요 조회 정책] 입고 ID별 요청 이력 조회, 제조사명·상태·요청기간 기반 이력 검색
 */
@Repository
public interface CoaRequestLogRepository extends JpaRepository<CoaRequestLog, Long>, JpaSpecificationExecutor<CoaRequestLog> {

    /**
     * 입고 ID에 대한 COA 요청 이력 목록을 조회합니다.
     *
     * @param inboundId 입고 식별자
     * @return 입고별 COA 요청 이력 목록
     */
    List<CoaRequestLog> findByInboundId(Long inboundId);

    /**
     * 입고 ID 기준으로 특정 상태가 아닌 COA 요청 이력 목록을 조회합니다.
     *
     * @param inboundId 입고 식별자
     * @param status    제외할 요청 상태
     * @return 해당 상태가 아닌 COA 요청 이력 목록
     */
    List<CoaRequestLog> findByInboundIdAndStatusNot(Long inboundId, String status);

    /**
     * 요청 상태 기준으로 COA 요청 이력 목록을 조회합니다.
     *
     * @param status 요청 상태
     * @return 해당 상태의 COA 요청 이력 목록
     */
    List<CoaRequestLog> findByStatus(String status);

    /**
     * 전체 COA 요청 이력을 요청일시(`requestedAt`) 역순(최신순)으로 조회합니다.
     *
     * @return 최신순으로 정렬된 전체 COA 요청 이력 목록
     */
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
