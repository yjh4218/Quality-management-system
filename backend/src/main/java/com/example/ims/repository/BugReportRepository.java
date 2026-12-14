package com.example.ims.repository;

import com.example.ims.entity.BugReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * [기능 정의] 사용자/시스템 자동 버그 리포트 및 개선 제안({@link BugReport}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link BugReport} (`bug_reports`)
 * [주요 조회 패턴] 수정·생성 시각 최신순 정렬, 리포트 유형·기간별 조회, 중복 장애 감지를 위한 최근 이력 조회, 미확인 건수 집계
 */
public interface BugReportRepository extends JpaRepository<BugReport, Long> {
    @Query("SELECT b FROM BugReport b ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findAllCustomOrdered();

    @Query("SELECT b FROM BugReport b WHERE UPPER(COALESCE(b.reportType, 'BUG')) = UPPER(:reportType) ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findByReportTypeCustomOrdered(@org.springframework.data.repository.query.Param("reportType") String reportType);

    @Query("SELECT b FROM BugReport b WHERE b.createdAt BETWEEN :startDt AND :endDt ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findAllInRangeCustomOrdered(
            @org.springframework.data.repository.query.Param("startDt") LocalDateTime startDt,
            @org.springframework.data.repository.query.Param("endDt") LocalDateTime endDt
    );

    @Query("SELECT b FROM BugReport b WHERE UPPER(COALESCE(b.reportType, 'BUG')) = UPPER(:reportType) AND b.createdAt BETWEEN :startDt AND :endDt ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findByReportTypeInRangeCustomOrdered(
            @org.springframework.data.repository.query.Param("reportType") String reportType,
            @org.springframework.data.repository.query.Param("startDt") LocalDateTime startDt,
            @org.springframework.data.repository.query.Param("endDt") LocalDateTime endDt
    );

    List<BugReport> findAllByOrderByCreatedAtDesc();

    Optional<BugReport> findFirstByScreenNameAndDescriptionAndCreatedAtAfterOrderByCreatedAtDesc(
        String screenName, String description, LocalDateTime since
    );

    Optional<BugReport> findFirstByScreenNameAndErrorCategoryAndCreatedAtAfterOrderByCreatedAtDesc(
        String screenName, String errorCategory, LocalDateTime since
    );

    List<BugReport> findByScreenNameAndErrorCategoryAndCreatedAtAfter(
        String screenName, String errorCategory, LocalDateTime since
    );

    long countByStatus(String status);

    List<BugReport> findByIsReadFalse();

    @Query("SELECT COUNT(b) FROM BugReport b WHERE b.isRead = false OR b.isRead IS NULL")
    long countUnread();
}
