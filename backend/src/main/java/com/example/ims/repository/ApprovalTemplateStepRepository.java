package com.example.ims.repository;

import com.example.ims.entity.ApprovalTemplateStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 전자결재 템플릿 결재선 단계({@link ApprovalTemplateStep}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalTemplateStep} (`approval_template_steps`)
 * [주요 조회 패턴] 템플릿 ID 기준 결재 순서(`stepOrder`) 오름차순 조회 및 템플릿별 단계 일괄 삭제
 */
@Repository
public interface ApprovalTemplateStepRepository extends JpaRepository<ApprovalTemplateStep, Long> {
    List<ApprovalTemplateStep> findByTemplateIdOrderByStepOrderAsc(Long templateId);
    void deleteByTemplateId(Long templateId);
}
