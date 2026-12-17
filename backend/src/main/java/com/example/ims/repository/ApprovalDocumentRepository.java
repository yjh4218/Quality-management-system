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
 * [주요 조회 정책] `@EntityGraph` 기반 N+1 방지, 결재선 순번(이전 단계 승인 완료 여부) 검증 수신함, 참조함, 기처리함 및 기간 필터 조회
 */
@Repository
public interface ApprovalDocumentRepository extends JpaRepository<ApprovalDocument, Long> {

    /**
     * 결재 문서 ID로 상세 정보를 조회합니다.
     * `@EntityGraph`로 `docType`, `template`, `submittedBy` 연관 엔티티를 함께 페치합니다.
     *
     * @param id 결재 문서 ID
     * @return 상세 연관 엔티티가 포함된 {@link ApprovalDocument} Optional
     */
    @EntityGraph(attributePaths = {"docType", "template", "submittedBy"})
    Optional<ApprovalDocument> findDetailById(Long id);

    /**
     * 특정 기안자가 작성한 결재 문서를 생성일시(`createdAt`) 내림차순으로 페이징 조회합니다.
     * `@EntityGraph`로 `docType`, `submittedBy`를 함께 로딩합니다.
     *
     * @param submittedById 기안자 사용자 ID
     * @param pageable      페이징 정보
     * @return 기안 문서 페이지 (최신순)
     */
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findBySubmittedByIdOrderByCreatedAtDesc(Long submittedById, Pageable pageable);

    /**
     * 문서 상태(`status`)별 결재 문서를 생성일시(`createdAt`) 내림차순으로 페이징 조회합니다.
     * `@EntityGraph`로 `docType`, `submittedBy`를 함께 로딩합니다.
     *
     * @param status   결재 문서 상태
     * @param pageable 페이징 정보
     * @return 상태별 결재 문서 페이지 (최신순)
     */
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);

    /**
     * 수신함(Inbox): 현재 사용자에게 차례가 도래한 대기(`PENDING`) 결재/합의 문서를 최신순으로 페이징 조회합니다.
     * `d.stepInstances` 조인 및 `NOT EXISTS` 서브쿼리로 이전 순번의 필수(비참조) 단계가 모두 승인(`APPROVED`)되었는지 검증하며,
     * `@EntityGraph`로 `docType`, `submittedBy`를 함께 로딩합니다.
     *
     * @param userId   결재/합의 담당자 사용자 ID
     * @param pageable 페이징 정보
     * @return 결재 대기 문서 페이지 (`createdAt` 내림차순)
     */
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

    /**
     * 참조함(Reference Inbox): 사용자가 참조(`REFERENCE`) 단계로 지정된 결재 문서를 최신순으로 페이징 조회합니다.
     * `d.stepInstances` 조인 및 `@EntityGraph`(`docType`, `submittedBy`)를 사용합니다.
     *
     * @param userId   참조자 사용자 ID
     * @param pageable 페이징 정보
     * @return 참조 문서 페이지 (`createdAt` 내림차순)
     */
    // 참조함 (Reference Inbox): 참조자로 지정된 문서
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    @Query("SELECT DISTINCT d FROM ApprovalDocument d " +
           "JOIN d.stepInstances s " +
           "WHERE s.assigneeUser.id = :userId " +
           "AND s.stepType = 'REFERENCE' " +
           "ORDER BY d.createdAt DESC")
    Page<ApprovalDocument> findReferencedForUser(@Param("userId") Long userId, Pageable pageable);

    /**
     * 기처리함: 사용자가 승인(`APPROVED`) 또는 반려(`REJECTED`) 처리한 결재 문서를 최신순으로 페이징 조회합니다.
     * `d.stepInstances` 조인 및 `@EntityGraph`(`docType`, `submittedBy`)를 사용합니다.
     *
     * @param userId   처리자 사용자 ID
     * @param pageable 페이징 정보
     * @return 기처리 결재 문서 페이지 (`createdAt` 내림차순)
     */
    // 내가 처리(승인/반려)했던 결재 건
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    @Query("SELECT DISTINCT d FROM ApprovalDocument d " +
           "JOIN d.stepInstances s " +
           "WHERE s.assigneeUser.id = :userId " +
           "AND s.status IN ('APPROVED', 'REJECTED') " +
           "ORDER BY d.createdAt DESC")
    Page<ApprovalDocument> findProcessedByAssignee(@Param("userId") Long userId, Pageable pageable);

    /**
     * 문서 유형 코드와 원본 레코드 ID로 연계된 결재 문서 목록을 생성일시 내림차순으로 조회합니다.
     *
     * @param docTypeCode    결재 문서 유형 코드
     * @param sourceRecordId 원본 업무 레코드 ID
     * @return 연계된 결재 문서 목록 (최신순)
     */
    // 원본 레코드 및 문서 유형으로 진행 중이거나 완료된 결재 조회
    List<ApprovalDocument> findByDocTypeCodeAndSourceRecordIdOrderByCreatedAtDesc(String docTypeCode, Long sourceRecordId);

    /**
     * 문서 유형 코드, 원본 레코드 ID 및 지정 상태 목록에 해당하는 가장 최신 결재 문서 1건을 조회합니다.
     *
     * @param docTypeCode    결재 문서 유형 코드
     * @param sourceRecordId 원본 업무 레코드 ID
     * @param statuses       조회 대상 상태 목록
     * @return 가장 최근 {@link ApprovalDocument} Optional (`createdAt` 내림차순)
     */
    Optional<ApprovalDocument> findFirstByDocTypeCodeAndSourceRecordIdAndStatusInOrderByCreatedAtDesc(
            String docTypeCode, Long sourceRecordId, List<String> statuses);

    /**
     * 특정 기안자의 지정된 생성일시 기간 내 결재 문서를 최신순으로 페이징 조회합니다.
     * `@EntityGraph`로 `docType`, `submittedBy`를 함께 로딩합니다.
     *
     * @param submittedById 기안자 사용자 ID
     * @param startDt       조회 시작 일시
     * @param endDt         조회 종료 일시
     * @param pageable      페이징 정보
     * @return 기간 내 기안 문서 페이지 (`createdAt` 내림차순)
     */
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findBySubmittedByIdAndCreatedAtBetweenOrderByCreatedAtDesc(
            Long submittedById, LocalDateTime startDt, LocalDateTime endDt, Pageable pageable);

    /**
     * 특정 상태 및 생성일시 기간 내 결재 문서를 최신순으로 페이징 조회합니다.
     * `@EntityGraph`로 `docType`, `submittedBy`를 함께 로딩합니다.
     *
     * @param status   결재 문서 상태
     * @param startDt  조회 시작 일시
     * @param endDt    조회 종료 일시
     * @param pageable 페이징 정보
     * @return 기간 내 상태별 결재 문서 페이지 (`createdAt` 내림차순)
     */
    @EntityGraph(attributePaths = {"docType", "submittedBy"})
    Page<ApprovalDocument> findByStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
            String status, LocalDateTime startDt, LocalDateTime endDt, Pageable pageable);

    /**
     * 지정된 기간 내에 생성된 문서 중 사용자가 참조(`REFERENCE`)로 지정된 결재 문서를 최신순으로 페이징 조회합니다.
     * `d.stepInstances` 조인 및 `@EntityGraph`(`docType`, `submittedBy`)를 사용합니다.
     *
     * @param userId   참조자 사용자 ID
     * @param startDt  조회 시작 일시
     * @param endDt    조회 종료 일시
     * @param pageable 페이징 정보
     * @return 기간 내 참조 문서 페이지 (`createdAt` 내림차순)
     */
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

    /**
     * 지정된 기간 내에 생성된 문서 중 사용자가 승인/반려 처리한 결재 문서를 최신순으로 페이징 조회합니다.
     * `d.stepInstances` 조인 및 `@EntityGraph`(`docType`, `submittedBy`)를 사용합니다.
     *
     * @param userId   처리자 사용자 ID
     * @param startDt  조회 시작 일시
     * @param endDt    조회 종료 일시
     * @param pageable 페이징 정보
     * @return 기간 내 기처리 결재 문서 페이지 (`createdAt` 내림차순)
     */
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
