package com.example.ims.repository;

import com.example.ims.entity.WmsInboundHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] WMS 입고 품질검사 변경 이력({@link WmsInboundHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link WmsInboundHistory} (`wms_inbound_histories`)
 * [주요 조회 패턴] 입고 건 ID 기준 수정일시 역순(최신순) 이력 조회
 */
public interface WmsInboundHistoryRepository extends JpaRepository<WmsInboundHistory, Long> {
    List<WmsInboundHistory> findByWmsInboundIdOrderByModifiedAtDesc(Long wmsInboundId);
}
