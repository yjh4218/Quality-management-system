package com.example.ims.repository;

import com.example.ims.entity.NcrActionItem;
import com.example.ims.entity.NcrActionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 부적합 보고서(NCR) 후속 조치항목({@link NcrActionItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link NcrActionItem} (`ncr_action_items`)
 * [주요 조회 정책] NCR ID별 순번 오름차순 조회, 상태별 필터링 및 건수 집계
 */
@Repository
public interface NcrActionItemRepository extends JpaRepository<NcrActionItem, Long> {

    /**
     * 특정 부적합 보고서(NCR)에 속한 후속 조치항목을 항목 순번(`itemOrder`) 및 ID 오름차순으로 조회합니다.
     *
     * @param ncrId 부적합 보고서 ID
     * @return 정렬된 NCR 후속 조치항목 목록
     */
    List<NcrActionItem> findByNcrReportIdOrderByItemOrderAscIdAsc(Long ncrId);

    /**
     * 특정 진행 상태의 NCR 후속 조치항목 목록을 조회합니다.
     *
     * @param status 조치항목 진행 상태
     * @return 해당 상태의 조치항목 목록
     */
    List<NcrActionItem> findByStatus(NcrActionStatus status);

    /**
     * 특정 NCR의 지정된 상태에 해당하는 후속 조치항목 건수를 집계합니다.
     *
     * @param ncrId 부적합 보고서 ID
     * @param status 조치항목 진행 상태
     * @return 조건에 일치하는 조치항목 건수
     */
    long countByNcrReportIdAndStatus(Long ncrId, NcrActionStatus status);
}
