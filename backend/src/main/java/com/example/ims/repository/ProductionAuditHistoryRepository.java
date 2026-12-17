package com.example.ims.repository;

import com.example.ims.entity.ProductionAuditHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 신제품 생산감리 변경 이력({@link ProductionAuditHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ProductionAuditHistory} (`production_audit_histories`)
 * [주요 조회 정책] 생산감리 ID 기준 수정일시 역순(최신순) 이력 조회
 */
public interface ProductionAuditHistoryRepository extends JpaRepository<ProductionAuditHistory, Long> {
    /**
     * 특정 생산감리 ID의 변경 이력을 수정일시(`modifiedAt`) 내림차순으로 조회합니다.
     *
     * @param auditId 대상 생산감리 ID
     * @return 최신순 정렬된 생산감리 변경 이력 목록
     */
    List<ProductionAuditHistory> findByAuditIdOrderByModifiedAtDesc(Long auditId);
}
