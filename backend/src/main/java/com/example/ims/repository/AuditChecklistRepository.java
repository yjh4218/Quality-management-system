package com.example.ims.repository;

import com.example.ims.entity.AuditChecklist;
import com.example.ims.entity.ChecklistResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 내부심사 체크리스트 항목({@link AuditChecklist}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditChecklist} (`audit_checklists`)
 * [주요 조회 정책] 내부심사 ID 기준 항목 목록 조회, 판정 결과(`ChecklistResult`)별 필터링 및 건수 집계
 */
@Repository
public interface AuditChecklistRepository extends JpaRepository<AuditChecklist, Long> {

    /**
     * 특정 내부심사의 체크리스트 항목 목록을 ID 오름차순으로 조회합니다.
     *
     * @param internalAuditId 내부심사 ID
     * @return 체크리스트 항목 목록 (`id` 오름차순)
     */
    List<AuditChecklist> findByInternalAuditIdOrderByIdAsc(Long internalAuditId);

    /**
     * 특정 내부심사에서 지정된 판정 결과(`ChecklistResult`)에 해당하는 체크리스트 항목을 조회합니다.
     *
     * @param internalAuditId 내부심사 ID
     * @param result          판정 결과
     * @return 조건에 일치하는 체크리스트 항목 목록
     */
    List<AuditChecklist> findByInternalAuditIdAndResult(Long internalAuditId, ChecklistResult result);

    /**
     * 특정 내부심사의 전체 체크리스트 항목 건수를 집계합니다.
     *
     * @param internalAuditId 내부심사 ID
     * @return 전체 항목 건수
     */
    long countByInternalAuditId(Long internalAuditId);

    /**
     * 특정 내부심사에서 지정된 판정 결과(`ChecklistResult`)에 해당하는 항목 건수를 집계합니다.
     *
     * @param internalAuditId 내부심사 ID
     * @param result          판정 결과
     * @return 해당 판정 결과의 항목 건수
     */
    long countByInternalAuditIdAndResult(Long internalAuditId, ChecklistResult result);
}
