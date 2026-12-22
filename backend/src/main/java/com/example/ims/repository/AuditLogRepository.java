package com.example.ims.repository;

import com.example.ims.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.time.LocalDateTime;

/**
 * [기능 정의] 규제 대응용 불변 감사 로그({@link AuditLog}) 조회 및 아카이브 이관 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditLog} (`audit_logs`, `audit_logs_archive`)
 * [주요 조회 정책] 엔티티·기간·키워드 검색(`CAST(:param AS String)`으로 PostgreSQL `lower(bytea)` 회피), 네이티브 SQL 기반 6개월 경과 로그 아카이브 이관·삭제
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    /**
     * 전체 감사 로그를 변경일시(`modifiedAt`) 내림차순으로 조회합니다.
     *
     * @return 전체 감사 로그 목록 (최신순)
     */
    List<AuditLog> findAllByOrderByModifiedAtDesc();

    /**
     * 특정 엔티티 유형 및 ID에 대한 감사 로그를 변경일시(`modifiedAt`) 내림차순으로 조회합니다.
     *
     * @param entityType 엔티티 유형명
     * @param entityId   엔티티 ID
     * @return 해당 엔티티의 감사 로그 목록 (최신순)
     */
    List<AuditLog> findByEntityTypeAndEntityIdOrderByModifiedAtDesc(String entityType, Long entityId);

    /**
     * 지정된 변경일시(`modifiedAt`) 범위 내의 감사 로그를 내림차순으로 조회합니다.
     *
     * @param start 조회 시작 일시
     * @param end   조회 종료 일시
     * @return 기간 내 감사 로그 목록 (최신순)
     */
    List<AuditLog> findByModifiedAtBetweenOrderByModifiedAtDesc(LocalDateTime start, LocalDateTime end);

    /**
     * 엔티티 유형, 검색 키워드(엔티티 ID 또는 설명), 일시 범위 조건으로 전체 감사 로그를 `modifiedAt` 내림차순 페이징 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 방지를 위해 `:entityType` 및 `:search`에 `CAST(... AS String)`을 적용합니다.
     *
     * @param entityType 엔티티 유형 필터 (null 허용)
     * @param search     LIKE 패턴 검색어 (null 허용)
     * @param start      조회 시작 일시 (null 허용)
     * @param end        조회 종료 일시 (null 허용)
     * @param pageable   페이징 정보
     * @return 검색된 감사 로그 페이지 (`modifiedAt` 내림차순)
     */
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

    /**
     * 접속/조회(`ACCESS`, `VIEW`) 로그를 제외한 데이터 변경 감사 로그를 `modifiedAt` 내림차순으로 페이징 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 방지를 위해 `:entityType` 및 `:search`에 `CAST(... AS String)`을 적용합니다.
     *
     * @param entityType 엔티티 유형 필터 (null 허용)
     * @param search     LIKE 패턴 검색어 (null 허용)
     * @param start      조회 시작 일시 (null 허용)
     * @param end        조회 종료 일시 (null 허용)
     * @param pageable   페이징 정보
     * @return 데이터 변경 감사 로그 페이지 (`modifiedAt` 내림차순)
     */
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

    /**
     * 지정된 기준 일시(`modifiedAt`) 이후에 기록된 감사 로그를 조회합니다.
     *
     * @param modifiedAt 조회 기준 일시
     * @return 기준 일시 이후 감사 로그 목록
     */
    List<AuditLog> findByModifiedAtAfter(LocalDateTime modifiedAt);

    /**
     * P2-5: 감사 로그 체인 append 시 최신 행을 조회합니다.
     */
    java.util.Optional<AuditLog> findTopByOrderByIdDesc();

    /**
     * P2-5: 체인 무결성 전체 검증을 위해 ID 오름차순으로 조회합니다.
     */
    List<AuditLog> findAllByOrderByIdAsc();

    /** 정기 검증이 전체를 한꺼번에 올리지 않도록 나눠 읽는다. */
    List<AuditLog> findTop1000ByIdGreaterThanOrderByIdAsc(Long id);

    /**
     * 지정된 기준 일시(`modifiedAt`) 이후의 최근 감사 로그 상위 50건을 내림차순으로 조회합니다.
     *
     * @param modifiedAt 조회 기준 일시
     * @return 최근 50건 감사 로그 목록 (`modifiedAt` 내림차순)
     */
    List<AuditLog> findTop50ByModifiedAtAfterOrderByModifiedAtDesc(LocalDateTime modifiedAt);

    /**
     * 네이티브 SQL을 사용하여 보존 기준 일시 이전의 감사 로그를 `audit_logs_archive` 테이블로 중복 없이 이관합니다.
     *
     * @param cutOffDate 아카이브 기준 일시
     * @return 아카이브 테이블에 삽입된 행 수
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "INSERT INTO audit_logs_archive (id, entity_type, entity_id, action, modifier, modifier_id, modifier_username, modifier_name, modifier_company, modified_at, description, old_value, new_value, change_detail, record_hash) " +
            "SELECT a.id, a.entity_type, a.entity_id, a.action, a.modifier, a.modifier_id, a.modifier_username, a.modifier_name, a.modifier_company, a.modified_at, a.description, a.old_value, a.new_value, a.change_detail, a.record_hash FROM audit_logs a " +
            "WHERE a.modified_at < :cutOffDate AND NOT EXISTS (SELECT 1 FROM audit_logs_archive arch WHERE arch.id = a.id)", nativeQuery = true)
    int archiveOldLogs(@org.springframework.data.repository.query.Param("cutOffDate") LocalDateTime cutOffDate);

    /**
     * 아카이브 이관이 완료된 보존 기준 일시 이전의 원본 감사 로그를 `audit_logs`에서 일괄 삭제합니다.
     *
     * @param cutOffDate 삭제 기준 일시
     * @return 삭제된 행 수
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "DELETE FROM audit_logs WHERE modified_at < :cutOffDate", nativeQuery = true)
    int deleteArchivedLogs(@org.springframework.data.repository.query.Param("cutOffDate") LocalDateTime cutOffDate);
}
