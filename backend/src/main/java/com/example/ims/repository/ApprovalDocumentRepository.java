package com.example.ims.repository;

import com.example.ims.entity.ApprovalDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 전자결재 문서({@link ApprovalDocument}) 기안·수신·참조·처리함 및 기간별 조회 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalDocument} (`approval_documents`)
 * [주요 조회 패턴] `@EntityGraph` 기반 N+1 방지, 결재선 순번(이전 단계 승인 완료 여부) 검증 수신함, 참조함, 기처리함 및 기간 필터 조회
 */
@Repository
public interface ApprovalDocumentRepository extends JpaRepository<ApprovalDocument, Long> {

    @EntityGraph(attributePaths = {"docType", "template", "submittedBy"})
    Optional<ApprovalDocument> findDetailById(Long id);

    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findBySubmittedByIdOrderByCreatedAtDesc(Long submittedById, Pageable pageable);

    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);

    // 수신함 (Inbox): 내게 차례가 온 결재/합의 건 (합의자 CONSENSUS 포함 및 이전 필수단계 완료 여부 검증)
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    @Query("SELECT DISTINCT d FROM ApprovalDocument d " +
           "JOIN d.stepInstances s " +
           "WHERE s.assigneeUser.id = :userId " +
           "AND s.status = 'PENDING' " +
           "AND d.status = 'PENDING' " +
           "AND s.stepType IN ('APPROVAL', 'CONSENSUS', 'AGREEMENT') " +
           "AND NOT EXISTS (" +
           "    SELECT 1 FROM ApprovalStepInstance prev " +
           "    WHERE prev.document = d " +
           "    AND prev.stepOrder < s.stepOrder " +
           "    AND prev.stepType != 'REFERENCE' " +
           "    AND prev.status != 'APPROVED'" +
           ") " +
           "ORDER BY d.createdAt DESC")
    Page<ApprovalDocument> findPendingForAssignee(@Param("userId") Long userId, Pageable pageable);

    // 참조함 (Reference Inbox): 참조자로 지정된 문서
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    @Query("SELECT DISTINCT d FROM ApprovalDocument d " +
           "JOIN d.stepInstances s " +
           "WHERE s.assigneeUser.id = :userId " +
           "AND s.stepType = 'REFERENCE' " +
           "ORDER BY d.createdAt DESC")
    Page<ApprovalDocument> findReferencedForUser(@Param("userId") Long userId, Pageable pageable);

    // 내가 처리(승인/반려)했던 결재 건
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    @Query("SELECT DISTINCT d FROM ApprovalDocument d " +
           "JOIN d.stepInstances s " +
           "WHERE s.assigneeUser.id = :userId " +
           "AND s.status IN ('APPROVED', 'REJECTED') " +
           "ORDER BY d.createdAt DESC")
    Page<ApprovalDocument> findProcessedByAssignee(@Param("userId") Long userId, Pageable pageable);

    // 원본 레코드 및 문서 유형으로 진행 중이거나 완료된 결재 조회
    List<ApprovalDocument> findByDocTypeCodeAndSourceRecordIdOrderByCreatedAtDesc(String docTypeCode, Long sourceRecordId);

    Optional<ApprovalDocument> findFirstByDocTypeCodeAndSourceRecordIdAndStatusInOrderByCreatedAtDesc(
            String docTypeCode, Long sourceRecordId, List<String> statuses);

    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findBySubmittedByIdAndCreatedAtBetweenOrderByCreatedAtDesc(
            Long submittedById, LocalDateTime startDt, LocalDateTime endDt, Pageable pageable);

    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findByStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
            String status, LocalDateTime startDt, LocalDateTime endDt, Pageable pageable);

    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    @Query("SELECT DISTINCT d FROM ApprovalDocument d " +
           "JOIN d.stepInstances s " +
           "WHERE s.assigneeUser.id = :userId " +
           "AND s.stepType = 'REFERENCE' " +
           "AND d.createdAt BETWEEN :startDt AND :endDt " +
           "ORDER BY d.createdAt DESC")
    Page<ApprovalDocument> findReferencedForUserBetween(
            @Param("userId") Long userId,
            @Param("startDt") LocalDateTime startDt,
            @Param("endDt") LocalDateTime endDt,
            Pageable pageable);

    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    @Query("SELECT DISTINCT d FROM ApprovalDocument d " +
           "JOIN d.stepInstances s " +
           "WHERE s.assigneeUser.id = :userId " +
           "AND s.status IN ('APPROVED', 'REJECTED') " +
           "AND d.createdAt BETWEEN :startDt AND :endDt " +
           "ORDER BY d.createdAt DESC")
    Page<ApprovalDocument> findProcessedByAssigneeBetween(
            @Param("userId") Long userId,
            @Param("startDt") LocalDateTime startDt,
            @Param("endDt") LocalDateTime endDt,
            Pageable pageable);
}
