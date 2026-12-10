package com.example.ims.repository;

import com.example.ims.entity.AccessLog;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;

public interface AccessLogRepository extends JpaRepository<AccessLog, Long> {
    List<AccessLog> findByUsernameOrderByCreatedAtDesc(String username);
    List<AccessLog> findAllByOrderByCreatedAtDesc();
    List<AccessLog> findTop200ByOrderByCreatedAtDesc();
    Page<AccessLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @org.springframework.data.jpa.repository.Query("SELECT a FROM AccessLog a WHERE " +
            "(CAST(:keyword AS string) IS NULL OR LOWER(a.username) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR LOWER(a.name) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR LOWER(a.action) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR LOWER(a.pageName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
            "(:startDate IS NULL OR a.createdAt >= :startDate) AND " +
            "(:endDate IS NULL OR a.createdAt <= :endDate)")
    Page<AccessLog> searchLogs(
            @org.springframework.data.repository.query.Param("keyword") String keyword,
            @org.springframework.data.repository.query.Param("startDate") java.time.LocalDateTime startDate,
            @org.springframework.data.repository.query.Param("endDate") java.time.LocalDateTime endDate,
            Pageable pageable);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("DELETE FROM AccessLog a WHERE a.createdAt < :cutoffDate")
    int deleteByCreatedAtBefore(@org.springframework.data.repository.query.Param("cutoffDate") java.time.LocalDateTime cutoffDate);
}
