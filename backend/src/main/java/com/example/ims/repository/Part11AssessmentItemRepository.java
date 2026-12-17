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
 * [주요 조회 정책] 표시순서 오름차순 조회, 조항 코드 조회 및 준수 상태별 건수 집계
 */
@Repository
public interface Part11AssessmentItemRepository extends JpaRepository<Part11AssessmentItem, Long> {

    /**
     * 모든 Part 11 적합성 평가 항목을 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @return 표시순서 오름차순 정렬된 평가 항목 목록
     */
    List<Part11AssessmentItem> findAllByOrderByDisplayOrderAsc();

    /**
     * 21 CFR Part 11 조항 코드(`sectionCode`)로 평가 항목을 단건 조회합니다.
     *
     * @param sectionCode 규정 조항 코드
     * @return 일치하는 평가 항목 Optional
     */
    Optional<Part11AssessmentItem> findBySectionCode(String sectionCode);

    /**
     * 특정 준수 상태(`Part11ComplianceStatus`)에 해당하는 평가 항목 건수를 집계합니다.
     *
     * @param status 집계할 준수 상태
     * @return 해당 상태의 평가 항목 수
     */
    long countByComplianceStatus(Part11ComplianceStatus status);
}
