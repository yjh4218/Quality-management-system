package com.example.ims.repository;

import com.example.ims.entity.Part11AssessmentItem;
import com.example.ims.entity.Part11ComplianceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 21 CFR Part 11 전자기록/전자서명 적합성 평가 항목({@link Part11AssessmentItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Part11AssessmentItem} (`part11_assessment_items`)
 * [주요 조회 패턴] 표시순서 오름차순 조회, 조항 코드 조회 및 준수 상태별 건수 집계
 */
@Repository
public interface Part11AssessmentItemRepository extends JpaRepository<Part11AssessmentItem, Long> {

    List<Part11AssessmentItem> findAllByOrderByDisplayOrderAsc();

    Optional<Part11AssessmentItem> findBySectionCode(String sectionCode);

    long countByComplianceStatus(Part11ComplianceStatus status);
}
