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
 * [주요 조회 패턴] 문서별 결재선 순번 오름차순 조회, 담당자·상태별 결재 대기 건 조회, 동일 순번 미완료 건수 집계
 */
@Repository
public interface ApprovalStepInstanceRepository extends JpaRepository<ApprovalStepInstance, Long> {

    @EntityGraph(attributePaths = {"assigneeUser"})
    List<ApprovalStepInstance> findByDocumentIdOrderByStepOrderAscIdAsc(Long documentId);

    @EntityGraph(attributePaths = {"document", "assigneeUser"})
    List<ApprovalStepInstance> findByDocumentIdAndStepOrder(Long documentId, Integer stepOrder);

    @EntityGraph(attributePaths = {"document", "assigneeUser"})
    Optional<ApprovalStepInstance> findByDocumentIdAndAssigneeUserIdAndStatus(Long documentId, Long assigneeUserId, String status);

    @EntityGraph(attributePaths = {"document", "assigneeUser"})
    List<ApprovalStepInstance> findByAssigneeUserIdAndStatus(Long assigneeUserId, String status);

    long countByDocumentIdAndStepOrderAndStatusNot(Long documentId, Integer stepOrder, String status);
}
