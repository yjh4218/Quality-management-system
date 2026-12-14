package com.example.ims.repository;

import com.example.ims.entity.NcrActionItem;
import com.example.ims.entity.NcrActionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 부적합 보고서(NCR) 후속 조치항목({@link NcrActionItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link NcrActionItem} (`ncr_action_items`)
 * [주요 조회 패턴] NCR ID별 순번 오름차순 조회, 상태별 필터링 및 건수 집계
 */
@Repository
public interface NcrActionItemRepository extends JpaRepository<NcrActionItem, Long> {

    List<NcrActionItem> findByNcrReportIdOrderByItemOrderAscIdAsc(Long ncrId);

    List<NcrActionItem> findByStatus(NcrActionStatus status);

    long countByNcrReportIdAndStatus(Long ncrId, NcrActionStatus status);
}
