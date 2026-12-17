package com.example.ims.repository;

import com.example.ims.entity.ApprovalHistoryLog;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 전자결재 문서 처리 이력({@link ApprovalHistoryLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalHistoryLog} (`approval_history_logs`)
 * [주요 조회 정책] `@EntityGraph`로 행위자(`actorUser`)를 함께 로딩하여 문서별 결재 이력 시간순 조회
 */
@Repository
public interface ApprovalHistoryLogRepository extends JpaRepository<ApprovalHistoryLog, Long> {

    /**
     * 특정 결재 문서의 처리 이력을 생성일시(`createdAt`) 오름차순으로 조회합니다.
     * `@EntityGraph`로 `actorUser`를 함께 로딩하여 N+1 조회를 방지합니다.
     *
     * @param documentId 결재 문서 ID
     * @return 결재 처리 이력 목록 (`createdAt` 오름차순)
     */
    @EntityGraph(attributePaths = {"actorUser"})
    List<ApprovalHistoryLog> findByDocumentIdOrderByCreatedAtAsc(Long documentId);
}
