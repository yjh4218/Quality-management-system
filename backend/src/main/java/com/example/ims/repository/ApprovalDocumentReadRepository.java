package com.example.ims.repository;

import com.example.ims.entity.ApprovalDocumentRead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * [기능 정의] 전자결재 문서 사용자별 열람(읽음) 상태({@link ApprovalDocumentRead}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalDocumentRead} (`approval_document_reads`)
 * [주요 조회 정책] 문서-사용자 열람 여부 확인, 다건 문서 읽음 ID 집합(`Set<Long>`) 일괄 조회
 */
@Repository
public interface ApprovalDocumentReadRepository extends JpaRepository<ApprovalDocumentRead, Long> {

    /**
     * 특정 사용자가 지정된 결재 문서를 열람했는지 여부를 확인합니다.
     *
     * @param documentId 결재 문서 ID
     * @param userId     사용자 ID
     * @return 열람 여부 (`true`: 열람 완료)
     */
    boolean existsByDocumentIdAndUserId(Long documentId, Long userId);

    /**
     * 결재 문서 ID와 사용자 ID로 열람 이력 단건을 조회합니다.
     *
     * @param documentId 결재 문서 ID
     * @param userId     사용자 ID
     * @return 조회된 {@link ApprovalDocumentRead} Optional
     */
    Optional<ApprovalDocumentRead> findByDocumentIdAndUserId(Long documentId, Long userId);

    /**
     * 특정 사용자의 지정된 결재 문서 ID 목록에 대한 열람 이력 목록을 조회합니다.
     *
     * @param userId      사용자 ID
     * @param documentIds 결재 문서 ID 컬렉션
     * @return 열람 이력 엔티티 목록
     */
    List<ApprovalDocumentRead> findByUserIdAndDocumentIdIn(Long userId, Collection<Long> documentIds);

    /**
     * 특정 사용자가 지정된 결재 문서 목록 중 이미 열람한 문서 ID 집합을 조회합니다.
     *
     * @param userId      사용자 ID
     * @param documentIds 대상 결재 문서 ID 컬렉션
     * @return 열람 완료된 문서 ID 집합
     */
    @Query("SELECT r.documentId FROM ApprovalDocumentRead r WHERE r.userId = :userId AND r.documentId IN :documentIds")
    Set<Long> findReadDocumentIdsByUserIdAndDocumentIdIn(@Param("userId") Long userId, @Param("documentIds") Collection<Long> documentIds);

    /**
     * 특정 사용자가 열람 완료한 전체 결재 문서 ID 집합을 조회합니다.
     *
     * @param userId 사용자 ID
     * @return 열람 완료된 전체 문서 ID 집합
     */
    @Query("SELECT r.documentId FROM ApprovalDocumentRead r WHERE r.userId = :userId")
    Set<Long> findAllReadDocumentIdsByUserId(@Param("userId") Long userId);
}
