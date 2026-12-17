package com.example.ims.repository;

import com.example.ims.entity.AccessLog;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;

/**
 * [기능 정의] 시스템 접속 및 SPA 페이지 뷰 이력({@link AccessLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AccessLog} (`access_logs`)
 * [주요 조회 정책] 사용자별 최신순 조회, 최근 200건 제한 조회, 키워드·기간 페이징 검색, 보존 기간 만료 로그 배치 삭제
 */
public interface AccessLogRepository extends JpaRepository<AccessLog, Long> {
    /**
     * 특정 사용자의 접속 로그를 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @param username 사용자 계정명
     * @return 해당 사용자의 접속 로그 목록 (최신순)
     */
    List<AccessLog> findByUsernameOrderByCreatedAtDesc(String username);

    /**
     * 전체 접속 로그를 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @return 전체 접속 로그 목록 (최신순)
     */
    List<AccessLog> findAllByOrderByCreatedAtDesc();

    /**
     * 최근 접속 로그 상위 200건을 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @return 최근 200건 접속 로그 목록 (최신순)
     */
    List<AccessLog> findTop200ByOrderByCreatedAtDesc();

    /**
     * 전체 접속 로그를 생성일시(`createdAt`) 내림차순으로 페이징 조회합니다.
     *
     * @param pageable 페이징 및 정렬 정보
     * @return 접속 로그 페이지 (최신순)
     */
    Page<AccessLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /**
     * 키워드(계정명·이름·액션·페이지명) 및 일시 범위 조건으로 접속 로그를 페이징 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 방지를 위해 `:keyword`에 `CAST(:keyword AS string)`을 적용합니다.
     *
     * @param keyword   검색 키워드 (null 허용)
     * @param startDate 조회 시작 일시 (null 허용)
     * @param endDate   조회 종료 일시 (null 허용)
     * @param pageable  페이징 및 정렬 정보
     * @return 조건에 일치하는 접속 로그 페이지
     */
    @org.springframework.data.jpa.repository.Query("SELECT a FROM AccessLog a WHERE " +
            "(CAST(:keyword AS string) IS NULL OR LOWER(a.username) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR LOWER(a.name) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR LOWER(a.action) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR LOWER(a.pageName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
            "(:startDate IS NULL OR a.createdAt >= :startDate) AND " +
            "(:endDate IS NULL OR a.createdAt <= :endDate)")
    Page<AccessLog> searchLogs(
            @org.springframework.data.repository.query.Param("keyword") String keyword,
            @org.springframework.data.repository.query.Param("startDate") java.time.LocalDateTime startDate,
            @org.springframework.data.repository.query.Param("endDate") java.time.LocalDateTime endDate,
            Pageable pageable);

    /**
     * 보존 기준 시각 이전의 만료된 트래픽 로그를 일괄 삭제합니다.
     *
     * @param cutoffDate 삭제 기준 일시
     * @return 삭제된 행 수
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("DELETE FROM AccessLog a WHERE a.createdAt < :cutoffDate")
    int deleteByCreatedAtBefore(@org.springframework.data.repository.query.Param("cutoffDate") java.time.LocalDateTime cutoffDate);
}
