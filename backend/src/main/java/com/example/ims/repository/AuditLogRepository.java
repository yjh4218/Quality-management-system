package com.example.ims.repository;

import com.example.ims.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.time.LocalDateTime;

/**
 * [기능 정의] 규제 대응용 불변 감사 로그({@link AuditLog}) 조회 및 아카이브 이관 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditLog} (`audit_logs`, `audit_logs_archive`)
 * [주요 조회 패턴] 엔티티·기간·키워드 검색(`CAST(:param AS String)`으로 PostgreSQL `lower(bytea)` 회피), 네이티브 SQL 기반 6개월 경과 로그 아카이브 이관·삭제
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findAllByOrderByModifiedAtDesc();

    List<AuditLog> findByEntityTypeAndEntityIdOrderByModifiedAtDesc(String entityType, Long entityId);

    List<AuditLog> findByModifiedAtBetweenOrderByModifiedAtDesc(LocalDateTime start, LocalDateTime end);

    @org.springframework.data.jpa.repository.Query("SELECT a FROM AuditLog a WHERE " +
            "(CAST(:entityType AS String) IS NULL OR a.entityType = :entityType) AND " +
            "(CAST(:search AS String) IS NULL OR CAST(a.entityId AS String) LIKE :search OR LOWER(CAST(a.description AS String)) LIKE :search) AND " +
            "(a.modifiedAt >= COALESCE(:start, a.modifiedAt)) AND " +
            "(a.modifiedAt <= COALESCE(:end, a.modifiedAt)) " +
            "ORDER BY a.modifiedAt DESC")
    org.springframework.data.domain.Page<AuditLog> searchLogs(
            @org.springframework.data.repository.query.Param("entityType") String entityType,
            @org.springframework.data.repository.query.Param("search") String search,
            @org.springframework.data.repository.query.Param("start") LocalDateTime start,
            @org.springframework.data.repository.query.Param("end") LocalDateTime end,
            org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Query("SELECT a FROM AuditLog a WHERE " +
            "(CAST(:entityType AS String) IS NULL OR a.entityType = :entityType) AND " +
            "(a.entityType NOT IN ('ACCESS', 'VIEW')) AND " +
            "(CAST(:search AS String) IS NULL OR CAST(a.entityId AS String) LIKE :search OR LOWER(CAST(a.description AS String)) LIKE :search) AND " +
            "(a.modifiedAt >= COALESCE(:start, a.modifiedAt)) AND " +
            "(a.modifiedAt <= COALESCE(:end, a.modifiedAt)) " +
            "ORDER BY a.modifiedAt DESC")
    org.springframework.data.domain.Page<AuditLog> searchDataLogs(
            @org.springframework.data.repository.query.Param("entityType") String entityType,
            @org.springframework.data.repository.query.Param("search") String search,
            @org.springframework.data.repository.query.Param("start") LocalDateTime start,
            @org.springframework.data.repository.query.Param("end") LocalDateTime end,
            org.springframework.data.domain.Pageable pageable);

    List<AuditLog> findByModifiedAtAfter(LocalDateTime modifiedAt);

    List<AuditLog> findTop50ByModifiedAtAfterOrderByModifiedAtDesc(LocalDateTime modifiedAt);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "INSERT INTO audit_logs_archive (id, entity_type, entity_id, action, modifier, modifier_id, modifier_username, modifier_name, modifier_company, modified_at, description, old_value, new_value, change_detail, record_hash) " +
            "SELECT a.id, a.entity_type, a.entity_id, a.action, a.modifier, a.modifier_id, a.modifier_username, a.modifier_name, a.modifier_company, a.modified_at, a.description, a.old_value, a.new_value, a.change_detail, a.record_hash FROM audit_logs a " +
            "WHERE a.modified_at < :cutOffDate AND NOT EXISTS (SELECT 1 FROM audit_logs_archive arch WHERE arch.id = a.id)", nativeQuery = true)
    int archiveOldLogs(@org.springframework.data.repository.query.Param("cutOffDate") LocalDateTime cutOffDate);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "DELETE FROM audit_logs WHERE modified_at < :cutOffDate", nativeQuery = true)
    int deleteArchivedLogs(@org.springframework.data.repository.query.Param("cutOffDate") LocalDateTime cutOffDate);
}
