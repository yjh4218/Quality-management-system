package com.example.ims.repository;

import com.example.ims.entity.ApprovalHistoryLog;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 전자결재 문서 처리 이력({@link ApprovalHistoryLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalHistoryLog} (`approval_history_logs`)
 * [주요 조회 패턴] `@EntityGraph`로 행위자(`actorUser`)를 함께 로딩하여 문서별 결재 이력 시간순 조회
 */
@Repository
public interface ApprovalHistoryLogRepository extends JpaRepository<ApprovalHistoryLog, Long> {

    @EntityGraph(attributePaths = {"actorUser"})
    List<ApprovalHistoryLog> findByDocumentIdOrderByCreatedAtAsc(Long documentId);
}
