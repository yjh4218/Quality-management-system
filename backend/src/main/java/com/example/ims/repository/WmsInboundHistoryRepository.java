package com.example.ims.repository;

import com.example.ims.entity.WmsInboundHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] WMS 입고 품질검사 변경 이력({@link WmsInboundHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link WmsInboundHistory} (`wms_inbound_histories`)
 * [주요 조회 정책] 입고 건 ID 기준 수정일시(`modifiedAt`) 내림차순(최신순) 변경 이력 조회
 */
public interface WmsInboundHistoryRepository extends JpaRepository<WmsInboundHistory, Long> {

    /**
     * 특정 WMS 입고 건에 대한 품질검사 변경 이력을 수정일시(`modifiedAt`) 내림차순으로 조회합니다.
     *
     * @param wmsInboundId WMS 입고 건 ID
     * @return 최신순으로 정렬된 변경 이력 목록
     */
    List<WmsInboundHistory> findByWmsInboundIdOrderByModifiedAtDesc(Long wmsInboundId);
}
