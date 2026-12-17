package com.example.ims.repository;

import com.example.ims.entity.ApprovalStepInstance;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 전자결재 문서의 개별 결재선 단계 인스턴스({@link ApprovalStepInstance}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalStepInstance} (`approval_step_instances`)
 * [주요 조회 정책] 문서별 결재선 순번 오름차순 조회, 담당자·상태별 결재 대기 건 조회, 동일 순번 미완료 건수 집계
 */
@Repository
public interface ApprovalStepInstanceRepository extends JpaRepository<ApprovalStepInstance, Long> {

    /**
     * 특정 결재 문서의 모든 결재선 단계 인스턴스를 순번(`stepOrder`) 및 ID 오름차순으로 조회합니다.
     * `@EntityGraph`로 담당자(`assigneeUser`)를 함께 로딩합니다.
     *
     * @param documentId 결재 문서 ID
     * @return 결재선 단계 인스턴스 목록 (`stepOrder` ASC, `id` ASC)
     */
    @EntityGraph(attributePaths = {"assigneeUser"})
    List<ApprovalStepInstance> findByDocumentIdOrderByStepOrderAscIdAsc(Long documentId);

    /**
     * 특정 결재 문서에서 지정된 순번(`stepOrder`)에 해당하는 결재선 단계 목록을 조회합니다.
     * `@EntityGraph`로 `document` 및 `assigneeUser`를 함께 로딩합니다.
     *
     * @param documentId 결재 문서 ID
     * @param stepOrder  결재 순번
     * @return 해당 순번의 결재선 단계 인스턴스 목록
     */
    @EntityGraph(attributePaths = {"document", "assigneeUser"})
    List<ApprovalStepInstance> findByDocumentIdAndStepOrder(Long documentId, Integer stepOrder);

    /**
     * 특정 결재 문서에서 담당자 및 단계 상태에 해당하는 결재선 단계 단건을 조회합니다.
     * `@EntityGraph`로 `document` 및 `assigneeUser`를 함께 로딩합니다.
     *
     * @param documentId     결재 문서 ID
     * @param assigneeUserId 담당자 사용자 ID
     * @param status         단계 상태 (예: `PENDING`)
     * @return 조건에 일치하는 {@link ApprovalStepInstance} Optional
     */
    @EntityGraph(attributePaths = {"document", "assigneeUser"})
    Optional<ApprovalStepInstance> findByDocumentIdAndAssigneeUserIdAndStatus(Long documentId, Long assigneeUserId, String status);

    /**
     * 특정 담당자의 지정 상태에 해당하는 결재선 단계 목록을 조회합니다.
     * `@EntityGraph`로 `document` 및 `assigneeUser`를 함께 로딩합니다.
     *
     * @param assigneeUserId 담당자 사용자 ID
     * @param status         단계 상태
     * @return 해당 상태의 결재선 단계 목록
     */
    @EntityGraph(attributePaths = {"document", "assigneeUser"})
    List<ApprovalStepInstance> findByAssigneeUserIdAndStatus(Long assigneeUserId, String status);

    /**
     * 특정 결재 문서의 동일 순번(`stepOrder`) 내에서 지정 상태가 아닌 단계 건수를 집계합니다.
     *
     * @param documentId 결재 문서 ID
     * @param stepOrder  결재 순번
     * @param status     제외할 상태 (예: `APPROVED`)
     * @return 미완료(지정 상태가 아닌) 단계 건수
     */
    long countByDocumentIdAndStepOrderAndStatusNot(Long documentId, Integer stepOrder, String status);
}
