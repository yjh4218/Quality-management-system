package com.example.ims.repository;

import com.example.ims.entity.BugReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.time.LocalDateTime;
import java.util.Optional;

public interface BugReportRepository extends JpaRepository<BugReport, Long> {
    @Query("SELECT b FROM BugReport b ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findAllCustomOrdered();

    @Query("SELECT b FROM BugReport b WHERE UPPER(COALESCE(b.reportType, 'BUG')) = UPPER(:reportType) ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findByReportTypeCustomOrdered(@org.springframework.data.repository.query.Param("reportType") String reportType);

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
