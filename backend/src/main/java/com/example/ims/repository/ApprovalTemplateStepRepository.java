package com.example.ims.repository;

import com.example.ims.entity.ApprovalTemplateStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 전자결재 템플릿 결재선 단계({@link ApprovalTemplateStep}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalTemplateStep} (`approval_template_steps`)
 * [주요 조회 정책] 템플릿 ID 기준 결재 순서(`stepOrder`) 오름차순 조회 및 템플릿별 단계 일괄 삭제
 */
@Repository
public interface ApprovalTemplateStepRepository extends JpaRepository<ApprovalTemplateStep, Long> {
    /**
     * 특정 결재선 템플릿의 단계 목록을 결재 순서(`stepOrder`) 오름차순으로 조회합니다.
     *
     * @param templateId 결재선 템플릿 ID
     * @return 결재선 단계 목록 (`stepOrder` 오름차순)
     */
    List<ApprovalTemplateStep> findByTemplateIdOrderByStepOrderAsc(Long templateId);

    /**
     * 특정 결재선 템플릿에 속한 모든 단계를 일괄 삭제합니다.
     *
     * @param templateId 결재선 템플릿 ID
     */
    void deleteByTemplateId(Long templateId);
}
