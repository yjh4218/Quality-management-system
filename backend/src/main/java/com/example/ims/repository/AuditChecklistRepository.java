package com.example.ims.repository;

import com.example.ims.entity.AuditChecklist;
import com.example.ims.entity.ChecklistResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 내부심사 체크리스트 항목({@link AuditChecklist}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditChecklist} (`audit_checklists`)
 * [주요 조회 패턴] 내부심사 ID 기준 항목 목록 조회, 판정 결과(`ChecklistResult`)별 필터링 및 건수 집계
 */
@Repository
public interface AuditChecklistRepository extends JpaRepository<AuditChecklist, Long> {

    List<AuditChecklist> findByInternalAuditIdOrderByIdAsc(Long internalAuditId);

    List<AuditChecklist> findByInternalAuditIdAndResult(Long internalAuditId, ChecklistResult result);

    long countByInternalAuditId(Long internalAuditId);

    long countByInternalAuditIdAndResult(Long internalAuditId, ChecklistResult result);
}
