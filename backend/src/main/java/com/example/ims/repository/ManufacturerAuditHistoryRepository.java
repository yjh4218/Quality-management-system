package com.example.ims.repository;

import com.example.ims.entity.ManufacturerAuditHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 제조사 정기/수시 감리 평가 변경 이력({@link ManufacturerAuditHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ManufacturerAuditHistory} (`manufacturer_audit_histories`)
 * [주요 조회 정책] 감리 ID 기준 수정일시 역순(최신순) 이력 조회
 */
public interface ManufacturerAuditHistoryRepository extends JpaRepository<ManufacturerAuditHistory, Long> {
    /**
     * 특정 제조사 감리 ID에 대한 변경 이력을 수정일시 역순(최신순)으로 조회합니다.
     *
     * @param auditId 제조사 감리 ID
     * @return 수정일시 내림차순 정렬된 감리 변경 이력 목록
     */
    List<ManufacturerAuditHistory> findByAuditIdOrderByModifiedAtDesc(Long auditId);
}
