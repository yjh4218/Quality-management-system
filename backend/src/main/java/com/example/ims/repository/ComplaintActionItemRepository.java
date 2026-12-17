package com.example.ims.repository;

import com.example.ims.entity.ComplaintActionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 불만 안전성 평가 후속 조치항목({@link ComplaintActionItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ComplaintActionItem} (`complaint_action_items`)
 * [주요 조회 정책] 안전성 평가 ID별 기한(`dueDate`) 오름차순 조회, 조치번호 조회 및 건수 집계
 */
@Repository
public interface ComplaintActionItemRepository extends JpaRepository<ComplaintActionItem, Long> {

    /**
     * 안전성 평가 ID에 속한 후속 조치항목을 완료 기한(`dueDate`) 오름차순으로 조회합니다.
     *
     * @param evaluationId 안전성 평가 식별자
     * @return 완료 기한 오름차순으로 정렬된 조치항목 목록
     */
    List<ComplaintActionItem> findByEvaluationIdOrderByDueDateAsc(Long evaluationId);

    /**
     * 조치항목 번호로 단건 조치항목을 조회합니다.
     *
     * @param actionItemNumber 조치항목 번호
     * @return 조회된 조치항목(없으면 빈 Optional)
     */
    Optional<ComplaintActionItem> findByActionItemNumber(String actionItemNumber);

    /**
     * 특정 안전성 평가 ID에 연결된 후속 조치항목 건수를 집계합니다.
     *
     * @param evaluationId 안전성 평가 식별자
     * @return 조치항목 건수
     */
    long countByEvaluationId(Long evaluationId);
}
